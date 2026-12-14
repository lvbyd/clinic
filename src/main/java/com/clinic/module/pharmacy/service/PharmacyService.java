package com.clinic.module.pharmacy.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.basic.entity.Department;
import com.clinic.module.basic.entity.Employee;
import com.clinic.module.basic.entity.Medicine;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.DepartmentMapper;
import com.clinic.module.basic.mapper.EmployeeMapper;
import com.clinic.module.basic.mapper.MedicineMapper;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.clinic.entity.Prescription;
import com.clinic.module.clinic.entity.PrescriptionItem;
import com.clinic.module.clinic.mapper.PrescriptionItemMapper;
import com.clinic.module.clinic.mapper.PrescriptionMapper;
import com.clinic.module.pharmacy.dto.BatchCreateDTO;
import com.clinic.module.pharmacy.dto.BatchVO;
import com.clinic.module.pharmacy.dto.DispenseDetailVO;
import com.clinic.module.pharmacy.dto.DispenseItemVO;
import com.clinic.module.pharmacy.dto.DispenseQueueVO;
import com.clinic.module.pharmacy.dto.MedicineStockVO;
import com.clinic.module.pharmacy.dto.StockLogVO;
import com.clinic.module.pharmacy.entity.MedicineBatch;
import com.clinic.module.pharmacy.entity.StockLog;
import com.clinic.module.pharmacy.mapper.MedicineBatchMapper;
import com.clinic.module.pharmacy.mapper.StockLogMapper;
import com.clinic.module.registration.entity.Registration;
import com.clinic.module.registration.mapper.RegistrationMapper;
import com.clinic.module.system.entity.SysUser;
import com.clinic.module.system.mapper.SysUserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PharmacyService {

    private static final int TYPE_IN = 1;
    private static final int TYPE_OUT = 2;
    private static final long NEAR_EXPIRY_DAYS = 90;

    private final PrescriptionMapper presMapper;
    private final PrescriptionItemMapper itemMapper;
    private final MedicineMapper medicineMapper;
    private final MedicineBatchMapper batchMapper;
    private final StockLogMapper logMapper;
    private final PatientMapper patientMapper;
    private final EmployeeMapper employeeMapper;
    private final DepartmentMapper departmentMapper;
    private final RegistrationMapper registrationMapper;
    private final SysUserMapper userMapper;

    public PharmacyService(PrescriptionMapper presMapper, PrescriptionItemMapper itemMapper,
                           MedicineMapper medicineMapper, MedicineBatchMapper batchMapper,
                           StockLogMapper logMapper, PatientMapper patientMapper,
                           EmployeeMapper employeeMapper, DepartmentMapper departmentMapper,
                           RegistrationMapper registrationMapper, SysUserMapper userMapper) {
        this.presMapper = presMapper;
        this.itemMapper = itemMapper;
        this.medicineMapper = medicineMapper;
        this.batchMapper = batchMapper;
        this.logMapper = logMapper;
        this.patientMapper = patientMapper;
        this.employeeMapper = employeeMapper;
        this.departmentMapper = departmentMapper;
        this.registrationMapper = registrationMapper;
        this.userMapper = userMapper;
    }

    public IPage<DispenseQueueVO> dispensePage(long page, long size, Integer status, String keyword) {
        var wrapper = Wrappers.<Prescription>lambdaQuery();
        if (status != null) {
            wrapper.eq(Prescription::getStatus, status);
        } else {
            wrapper.eq(Prescription::getStatus, 2);
        }
        if (StringUtils.hasText(keyword)) {
            List<Long> patientIds = patientMapper.selectList(Wrappers.<Patient>lambdaQuery()
                            .like(Patient::getName, keyword)
                            .or().like(Patient::getPhone, keyword))
                    .stream().map(Patient::getId).toList();
            wrapper.and(q -> {
                q.like(Prescription::getPresNo, keyword);
                if (!patientIds.isEmpty()) {
                    q.or().in(Prescription::getPatientId, patientIds);
                }
            });
        }
        wrapper.orderByAsc(Prescription::getStatus).orderByDesc(Prescription::getId);

        IPage<Prescription> result = presMapper.selectPage(new Page<>(page, size), wrapper);
        List<Prescription> records = result.getRecords();
        if (records.isEmpty()) {
            return result.convert(p -> toQueueVO(p, null, null, 0L));
        }
        Map<Long, Patient> patients = patientMapper.selectBatchIds(
                        records.stream().map(Prescription::getPatientId).distinct().toList())
                .stream().collect(Collectors.toMap(Patient::getId, Function.identity()));
        Map<Long, Employee> doctors = employeeMapper.selectBatchIds(
                        records.stream().map(Prescription::getDoctorId).distinct().toList())
                .stream().collect(Collectors.toMap(Employee::getId, Function.identity()));
        Map<Long, Long> counts = itemMapper.selectList(Wrappers.<PrescriptionItem>lambdaQuery()
                        .in(PrescriptionItem::getPresId, records.stream().map(Prescription::getId).toList()))
                .stream().collect(Collectors.groupingBy(PrescriptionItem::getPresId, Collectors.counting()));
        return result.convert(p -> toQueueVO(p, patients.get(p.getPatientId()),
                doctors.get(p.getDoctorId()), counts.getOrDefault(p.getId(), 0L)));
    }

    public DispenseDetailVO dispenseDetail(Long presId) {
        Prescription pres = requirePrescription(presId);
        Registration reg = registrationMapper.selectById(pres.getRegId());
        Patient patient = patientMapper.selectById(pres.getPatientId());
        Employee doctor = employeeMapper.selectById(pres.getDoctorId());
        Department dept = reg == null ? null : departmentMapper.selectById(reg.getDeptId());
        List<PrescriptionItem> items = itemMapper.selectList(Wrappers.<PrescriptionItem>lambdaQuery()
                .eq(PrescriptionItem::getPresId, presId));
        Map<Long, Medicine> medicines = items.isEmpty() ? Collections.emptyMap()
                : medicineMapper.selectBatchIds(items.stream().map(PrescriptionItem::getMedicineId).toList())
                .stream().collect(Collectors.toMap(Medicine::getId, Function.identity()));
        Map<Long, Integer> available = availableMap(items.stream()
                .map(PrescriptionItem::getMedicineId).distinct().toList());

        List<DispenseItemVO> itemVOs = items.stream().map(item -> {
            Medicine med = medicines.get(item.getMedicineId());
            int usable = available.getOrDefault(item.getMedicineId(), 0);
            return new DispenseItemVO(item.getMedicineId(), item.getMedicineName(), item.getSpec(),
                    med == null ? null : med.getUnit(), item.getQuantity(), item.getUnitPrice(),
                    item.getSubtotal(), med == null ? 0 : med.getStockTotal(), usable,
                    usable < item.getQuantity());
        }).toList();

        return new DispenseDetailVO(pres.getId(), pres.getPresNo(),
                reg == null ? null : reg.getRegNo(),
                patient == null ? null : patient.getName(),
                patient == null ? null : patient.getGender(),
                patient == null ? null : patient.getPhone(),
                patient == null ? null : patient.getAllergyHistory(),
                doctor == null ? null : doctor.getName(),
                dept == null ? null : dept.getDeptName(),
                pres.getDiagnosis(), pres.getAdvice(), pres.getTotalAmount(), pres.getStatus(),
                pres.getCreateTime(), itemVOs);
    }

    @Transactional
    public Map<String, Object> dispense(Long presId, Long operatorId) {
        Prescription pres = requirePrescription(presId);
        if (pres.getStatus() == 3) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该处方已发药，不能重复发药");
        }
        if (pres.getStatus() == 4) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该处方已退药，不能发药");
        }
        if (pres.getStatus() == 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "处方尚未缴费，请先到收费窗口完成收费");
        }
        if (pres.getStatus() != 2) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该处方当前状态不可发药");
        }
        List<PrescriptionItem> items = itemMapper.selectList(Wrappers.<PrescriptionItem>lambdaQuery()
                .eq(PrescriptionItem::getPresId, presId));
        if (items.isEmpty()) {
            throw new BizException(ErrorCode.BIZ_ERROR, "处方没有药品明细");
        }

        LocalDate today = LocalDate.now();
        List<String> warnings = new ArrayList<>();
        for (PrescriptionItem item : items) {
            Medicine medicine = medicineMapper.selectById(item.getMedicineId());
            if (medicine == null) {
                throw new BizException(ErrorCode.BIZ_ERROR, "药品「" + item.getMedicineName() + "」不存在");
            }
            int need = item.getQuantity();
            if (medicine.getStockTotal() < need) {
                throw new BizException(ErrorCode.BIZ_ERROR, "药品「" + medicine.getMedName()
                        + "」库存不足，现有 " + medicine.getStockTotal() + "，需要 " + need);
            }

            List<MedicineBatch> batches = batchMapper.selectList(Wrappers.<MedicineBatch>lambdaQuery()
                    .eq(MedicineBatch::getMedicineId, item.getMedicineId())
                    .gt(MedicineBatch::getQuantity, 0)
                    .orderByAsc(MedicineBatch::getExpireDate));
            int remaining = need;
            for (MedicineBatch batch : batches) {
                if (remaining == 0) {
                    break;
                }
                if (batch.getExpireDate().isBefore(today)) {
                    warnings.add("批号 " + batch.getBatchNo() + " 已过期，已跳过");
                    continue;
                }
                int take = Math.min(batch.getQuantity(), remaining);
                if (batchMapper.deduct(batch.getId(), take) == 0) {
                    continue;
                }
                remaining -= take;
                log(medicine.getId(), batch.getId(), TYPE_OUT, take, pres.getPresNo(),
                        operatorId, "发药扣减 " + batch.getBatchNo());
            }
            if (remaining > 0) {
                throw new BizException(ErrorCode.BIZ_ERROR, "药品「" + medicine.getMedName()
                        + "」可用批次库存不足，还差 " + remaining);
            }
            if (medicineMapper.deductStock(medicine.getId(), need) == 0) {
                throw new BizException(ErrorCode.BIZ_ERROR, "药品「" + medicine.getMedName()
                        + "」库存扣减失败，请重试");
            }
        }

        pres.setStatus(3);
        presMapper.updateById(pres);

        if (pres.getRegId() != null) {
            registrationMapper.update(null, Wrappers.<Registration>lambdaUpdate()
                    .eq(Registration::getId, pres.getRegId())
                    .eq(Registration::getVisitStatus, 3)
                    .set(Registration::getVisitStatus, 4));
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("presNo", pres.getPresNo());
        summary.put("itemCount", items.size());
        summary.put("warnings", warnings);
        return summary;
    }

    public IPage<MedicineStockVO> stockPage(long page, long size, String keyword, Boolean warnOnly) {
        var wrapper = Wrappers.<Medicine>lambdaQuery();
        if (StringUtils.hasText(keyword)) {
            wrapper.and(q -> q.like(Medicine::getMedName, keyword)
                    .or().like(Medicine::getGenericName, keyword)
                    .or().like(Medicine::getMedCode, keyword));
        }
        if (Boolean.TRUE.equals(warnOnly)) {
            wrapper.apply("stock_total <= warn_stock");
        }
        wrapper.orderByAsc(Medicine::getMedCode);

        IPage<Medicine> result = medicineMapper.selectPage(new Page<>(page, size), wrapper);
        List<Medicine> records = result.getRecords();
        LocalDate today = LocalDate.now();
        LocalDate nearLine = today.plusDays(NEAR_EXPIRY_DAYS);
        Map<Long, List<MedicineBatch>> batchMap = records.isEmpty() ? Collections.emptyMap()
                : batchMapper.selectList(Wrappers.<MedicineBatch>lambdaQuery()
                        .in(MedicineBatch::getMedicineId, records.stream().map(Medicine::getId).toList()))
                .stream().collect(Collectors.groupingBy(MedicineBatch::getMedicineId));

        return result.convert(m -> {
            List<MedicineBatch> batches = batchMap.getOrDefault(m.getId(), List.of());
            long batchCount = batches.size();
            long near = batches.stream()
                    .filter(b -> b.getQuantity() > 0 && !b.getExpireDate().isBefore(today)
                            && !b.getExpireDate().isAfter(nearLine))
                    .count();
            long expired = batches.stream()
                    .filter(b -> b.getQuantity() > 0 && b.getExpireDate().isBefore(today))
                    .count();
            return new MedicineStockVO(m.getId(), m.getMedCode(), m.getMedName(), m.getSpec(),
                    m.getUnit(), m.getType(), m.getPrice(), m.getStockTotal(), m.getWarnStock(),
                    m.getStockTotal() <= m.getWarnStock(), batchCount, near, expired);
        });
    }

    public List<BatchVO> batches(Long medicineId) {
        List<MedicineBatch> list = batchMapper.selectList(Wrappers.<MedicineBatch>lambdaQuery()
                .eq(MedicineBatch::getMedicineId, medicineId)
                .orderByAsc(MedicineBatch::getExpireDate));
        Medicine medicine = medicineMapper.selectById(medicineId);
        LocalDate today = LocalDate.now();
        return list.stream().map(b -> {
            long days = ChronoUnit.DAYS.between(today, b.getExpireDate());
            int state = days < 0 ? 3 : (days <= NEAR_EXPIRY_DAYS ? 2 : 1);
            return new BatchVO(b.getId(), b.getMedicineId(),
                    medicine == null ? null : medicine.getMedName(), b.getBatchNo(),
                    b.getProductionDate(), b.getExpireDate(), b.getQuantity(), days, state);
        }).toList();
    }

    @Transactional
    public Long createBatch(BatchCreateDTO dto, Long operatorId) {
        Medicine medicine = medicineMapper.selectById(dto.medicineId());
        if (medicine == null) {
            throw new BizException(ErrorCode.BIZ_ERROR, "药品不存在");
        }
        if (dto.expireDate().isBefore(LocalDate.now())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "有效期不能早于今天");
        }
        if (dto.productionDate() != null && dto.productionDate().isAfter(dto.expireDate())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "生产日期不能晚于有效期");
        }
        String batchNo = dto.batchNo().trim();
        MedicineBatch exist = batchMapper.selectOne(Wrappers.<MedicineBatch>lambdaQuery()
                .eq(MedicineBatch::getMedicineId, dto.medicineId())
                .eq(MedicineBatch::getBatchNo, batchNo)
                .last("LIMIT 1"));

        Long batchId;
        if (exist != null) {
            if (!exist.getExpireDate().equals(dto.expireDate())) {
                throw new BizException(ErrorCode.BIZ_ERROR, "同批号的有效期与已有记录不一致，请核对");
            }
            batchMapper.restore(exist.getId(), dto.quantity());
            batchId = exist.getId();
        } else {
            MedicineBatch batch = new MedicineBatch();
            batch.setMedicineId(dto.medicineId());
            batch.setBatchNo(batchNo);
            batch.setProductionDate(dto.productionDate());
            batch.setExpireDate(dto.expireDate());
            batch.setQuantity(dto.quantity());
            batchMapper.insert(batch);
            batchId = batch.getId();
        }
        medicineMapper.addStock(dto.medicineId(), dto.quantity());
        log(dto.medicineId(), batchId, TYPE_IN, dto.quantity(), null, operatorId,
                StringUtils.hasText(dto.remark()) ? dto.remark() : "批次入库 " + batchNo);
        return batchId;
    }

    public IPage<StockLogVO> logs(long page, long size, Long medicineId) {
        var wrapper = Wrappers.<StockLog>lambdaQuery();
        if (medicineId != null) {
            wrapper.eq(StockLog::getMedicineId, medicineId);
        }
        wrapper.orderByDesc(StockLog::getId);

        IPage<StockLog> result = logMapper.selectPage(new Page<>(page, size), wrapper);
        List<StockLog> records = result.getRecords();
        if (records.isEmpty()) {
            return result.convert(l -> toLogVO(l, null, null, null));
        }
        Map<Long, Medicine> medicines = medicineMapper.selectBatchIds(
                        records.stream().map(StockLog::getMedicineId).distinct().toList())
                .stream().collect(Collectors.toMap(Medicine::getId, Function.identity()));
        List<Long> batchIds = records.stream().map(StockLog::getBatchId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, MedicineBatch> batches = batchIds.isEmpty() ? Collections.emptyMap()
                : batchMapper.selectBatchIds(batchIds).stream()
                .collect(Collectors.toMap(MedicineBatch::getId, Function.identity()));
        List<Long> userIds = records.stream().map(StockLog::getOperatorId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, SysUser> users = userIds.isEmpty() ? Collections.emptyMap()
                : userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getId, Function.identity()));
        return result.convert(l -> toLogVO(l, medicines.get(l.getMedicineId()),
                batches.get(l.getBatchId()), users.get(l.getOperatorId())));
    }

    private Map<Long, Integer> availableMap(List<Long> medicineIds) {
        if (medicineIds.isEmpty()) {
            return Collections.emptyMap();
        }
        LocalDate today = LocalDate.now();
        return batchMapper.selectList(Wrappers.<MedicineBatch>lambdaQuery()
                        .in(MedicineBatch::getMedicineId, medicineIds)
                        .gt(MedicineBatch::getQuantity, 0)
                        .ge(MedicineBatch::getExpireDate, today))
                .stream().collect(Collectors.groupingBy(MedicineBatch::getMedicineId,
                        Collectors.summingInt(MedicineBatch::getQuantity)));
    }

    private void log(Long medicineId, Long batchId, int type, int quantity, String bizNo,
                     Long operatorId, String remark) {
        StockLog log = new StockLog();
        log.setMedicineId(medicineId);
        log.setBatchId(batchId);
        log.setType(type);
        log.setQuantity(quantity);
        log.setBizNo(bizNo);
        log.setOperatorId(operatorId);
        log.setRemark(remark);
        logMapper.insert(log);
    }

    private Prescription requirePrescription(Long presId) {
        Prescription pres = presId == null ? null : presMapper.selectById(presId);
        if (pres == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "处方不存在");
        }
        return pres;
    }

    private DispenseQueueVO toQueueVO(Prescription pres, Patient patient, Employee doctor, long itemCount) {
        return new DispenseQueueVO(pres.getId(), pres.getPresNo(), pres.getRegId(),
                patient == null ? null : patient.getName(),
                doctor == null ? null : doctor.getName(),
                pres.getDiagnosis(), pres.getTotalAmount(), pres.getStatus(),
                (int) itemCount, pres.getCreateTime());
    }

    private StockLogVO toLogVO(StockLog log, Medicine medicine, MedicineBatch batch, SysUser user) {
        return new StockLogVO(log.getId(), log.getMedicineId(),
                medicine == null ? null : medicine.getMedName(),
                batch == null ? null : batch.getBatchNo(),
                log.getType(), log.getQuantity(), log.getBizNo(),
                user == null ? null : user.getRealName(),
                log.getRemark(), log.getCreateTime());
    }
}
