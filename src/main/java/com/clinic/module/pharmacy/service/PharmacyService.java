package com.clinic.module.pharmacy.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.audit.service.AuditLogService;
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
import com.clinic.module.pharmacy.dto.DrugReturnResultVO;
import com.clinic.module.pharmacy.dto.MedicineStockVO;
import com.clinic.module.pharmacy.dto.StockLogVO;
import com.clinic.module.pharmacy.entity.MedicineBatch;
import com.clinic.module.pharmacy.entity.StockLog;
import com.clinic.module.pharmacy.mapper.MedicineBatchMapper;
import com.clinic.module.pharmacy.mapper.DispenseDetailMapper;
import com.clinic.module.pharmacy.entity.DispenseDetail;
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
    private static final int TYPE_RETURN = 3;
    private static final long NEAR_EXPIRY_DAYS = 90;

    private final PrescriptionMapper presMapper;
    private final PrescriptionItemMapper itemMapper;
    private final MedicineMapper medicineMapper;
    private final MedicineBatchMapper batchMapper;
    private final StockLogMapper logMapper;
    private final DispenseDetailMapper dispenseDetailMapper;
    private final PatientMapper patientMapper;
    private final EmployeeMapper employeeMapper;
    private final DepartmentMapper departmentMapper;
    private final RegistrationMapper registrationMapper;
    private final SysUserMapper userMapper;
    private final AuditLogService auditLogService;

    public PharmacyService(PrescriptionMapper presMapper, PrescriptionItemMapper itemMapper,
                           MedicineMapper medicineMapper, MedicineBatchMapper batchMapper,
                           StockLogMapper logMapper, DispenseDetailMapper dispenseDetailMapper, PatientMapper patientMapper,
                           EmployeeMapper employeeMapper, DepartmentMapper departmentMapper,
                           RegistrationMapper registrationMapper, SysUserMapper userMapper,
                           AuditLogService auditLogService) {
        this.presMapper = presMapper;
        this.itemMapper = itemMapper;
        this.medicineMapper = medicineMapper;
        this.batchMapper = batchMapper;
        this.logMapper = logMapper;
        this.dispenseDetailMapper = dispenseDetailMapper;
        this.patientMapper = patientMapper;
        this.employeeMapper = employeeMapper;
        this.departmentMapper = departmentMapper;
        this.registrationMapper = registrationMapper;
        this.userMapper = userMapper;
        this.auditLogService = auditLogService;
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
            return result.convert(p -> toQueueVO(p, null, null, 0L, null));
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
        Map<Long, DispenseRisk> risks = dispenseRisks(records);
        return result.convert(p -> toQueueVO(p, patients.get(p.getPatientId()),
                doctors.get(p.getDoctorId()), counts.getOrDefault(p.getId(), 0L), risks.get(p.getId())));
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
                DispenseDetail detail = new DispenseDetail();
                detail.setPrescriptionItemId(item.getId());
                detail.setMedicineBatchId(batch.getId());
                detail.setBatchNo(batch.getBatchNo());
                detail.setExpireDate(batch.getExpireDate());
                detail.setQuantity(take);
                detail.setReturnedQuantity(0);
                detail.setStatus(1);
                detail.setDispensedBy(operatorId);
                detail.setDispensedTime(LocalDateTime.now());
                detail.setCreateBy("dispense:" + pres.getPresNo());
                dispenseDetailMapper.insert(detail);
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

        int presUpdated = presMapper.update(null, Wrappers.<Prescription>lambdaUpdate()
                .eq(Prescription::getId, pres.getId())
                .eq(Prescription::getStatus, 2)
                .set(Prescription::getStatus, 3));
        if (presUpdated == 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "处方状态已变化，请刷新后重试");
        }

        if (pres.getRegId() != null) {
            int regUpdated = registrationMapper.update(null, Wrappers.<Registration>lambdaUpdate()
                    .eq(Registration::getId, pres.getRegId())
                    .eq(Registration::getVisitStatus, 3)
                    .set(Registration::getVisitStatus, 4));
            if (regUpdated == 0) {
                throw new BizException(ErrorCode.BIZ_ERROR, "挂号状态异常，无法完成发药");
            }
        }

        auditLogService.record("PHARMACY", "DISPENSE", "PRESCRIPTION", pres.getId(),
                pres.getPresNo(), operatorId,
                "发药完成，库存按近效期优先扣减",
                "处方：已缴费；挂号：已开方",
                "处方：已发药；挂号：已完成；药品：" + items.stream()
                        .map(i -> i.getMedicineName() + "×" + i.getQuantity())
                        .collect(Collectors.joining("、")));

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("presNo", pres.getPresNo());
        summary.put("itemCount", items.size());
        summary.put("warnings", warnings);
        return summary;
    }

    /**
     * 按原发药流水精确回补批次和汇总库存。该方法在财务退款事务内调用。
     */
    @Transactional
    public DrugReturnResultVO returnDispensed(Prescription pres, Long operatorId, String reason) {
        if (pres == null) {
            throw new BizException(ErrorCode.BIZ_ERROR, "处方不存在");
        }
        if (pres.getStatus() == 4) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该处方药品已退回，不能重复退药");
        }
        if (pres.getStatus() != 3) {
            throw new BizException(ErrorCode.BIZ_ERROR, "只有已发药的处方需要办理退药");
        }

        List<PrescriptionItem> items = itemMapper.selectList(
                Wrappers.<PrescriptionItem>lambdaQuery().eq(PrescriptionItem::getPresId, pres.getId()));
        List<StockLog> outbound = logMapper.selectList(Wrappers.<StockLog>lambdaQuery()
                .eq(StockLog::getBizNo, pres.getPresNo())
                .eq(StockLog::getType, TYPE_OUT)
                .orderByAsc(StockLog::getId));
        if (items.isEmpty() || outbound.isEmpty()) {
            throw new BizException(ErrorCode.BIZ_ERROR, "找不到原发药流水，无法安全退药");
        }

        Map<Long, Integer> expected = items.stream().collect(Collectors.groupingBy(
                PrescriptionItem::getMedicineId, Collectors.summingInt(PrescriptionItem::getQuantity)));
        Map<Long, Integer> dispensed = outbound.stream()
                .filter(l -> l.getMedicineId() != null && l.getQuantity() != null)
                .collect(Collectors.groupingBy(StockLog::getMedicineId,
                        Collectors.summingInt(StockLog::getQuantity)));
        if (!expected.equals(dispensed)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "原发药流水与处方明细不一致，请联系管理员核对");
        }

        int claimed = presMapper.update(null, Wrappers.<Prescription>lambdaUpdate()
                .eq(Prescription::getId, pres.getId())
                .eq(Prescription::getStatus, 3)
                .set(Prescription::getStatus, 4));
        if (claimed == 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "处方状态已变化，请刷新后重试");
        }

        Map<Long, Integer> restoreByBatch = new LinkedHashMap<>();
        for (StockLog outboundLog : outbound) {
            if (outboundLog.getBatchId() == null || outboundLog.getQuantity() == null
                    || outboundLog.getQuantity() <= 0) {
                throw new BizException(ErrorCode.BIZ_ERROR, "原发药流水缺少有效批次信息，无法退药");
            }
            restoreByBatch.merge(outboundLog.getBatchId(), outboundLog.getQuantity(), Integer::sum);
        }

        List<String> batchDetails = new ArrayList<>();
        int totalQuantity = 0;
        for (Map.Entry<Long, Integer> entry : restoreByBatch.entrySet()) {
            Long batchId = entry.getKey();
            int quantity = entry.getValue();
            MedicineBatch batch = batchMapper.selectById(batchId);
            if (batch == null) {
                throw new BizException(ErrorCode.BIZ_ERROR, "原发药批次已不存在，无法退药");
            }
            if (batchMapper.restore(batchId, quantity) == 0) {
                throw new BizException(ErrorCode.BIZ_ERROR, "批次库存回补失败，请重试");
            }
            if (medicineMapper.addStock(batch.getMedicineId(), quantity) == 0) {
                throw new BizException(ErrorCode.BIZ_ERROR, "药品汇总库存回补失败，请重试");
            }
            log(batch.getMedicineId(), batchId, TYPE_RETURN, quantity, pres.getPresNo(),
                    operatorId, "退药回补 " + batch.getBatchNo()
                            + (StringUtils.hasText(reason) ? "：" + reason : ""));
            Medicine medicine = medicineMapper.selectById(batch.getMedicineId());
            batchDetails.add((medicine == null ? "药品" : medicine.getMedName())
                    + " / 批号 " + batch.getBatchNo() + " +" + quantity);
            totalQuantity += quantity;
        }

        List<DispenseDetail> details = dispenseDetailMapper.selectList(
                Wrappers.<DispenseDetail>lambdaQuery().in(DispenseDetail::getPrescriptionItemId,
                        items.stream().map(PrescriptionItem::getId).toList()));
        for (DispenseDetail detail : details) {
            detail.setReturnedQuantity(detail.getQuantity());
            detail.setStatus(3);
            detail.setReturnedTime(LocalDateTime.now());
            dispenseDetailMapper.updateById(detail);
        }

        if (pres.getRegId() != null) {
            int regUpdated = registrationMapper.update(null, Wrappers.<Registration>lambdaUpdate()
                    .eq(Registration::getId, pres.getRegId())
                    .eq(Registration::getVisitStatus, 4)
                    .set(Registration::getVisitStatus, 6));
            if (regUpdated == 0) {
                throw new BizException(ErrorCode.BIZ_ERROR, "挂号状态异常，无法完成退药");
            }
        }

        auditLogService.record("PHARMACY", "DRUG_RETURN", "PRESCRIPTION", pres.getId(),
                pres.getPresNo(), operatorId,
                "已发药处方办理退药并回补原批次",
                "处方：已发药；挂号：已完成",
                "处方：已退；挂号：已退费；回补：" + String.join("、", batchDetails));

        return new DrugReturnResultVO(pres.getId(), pres.getPresNo(), items.size(),
                totalQuantity, batchDetails);
    }

    public IPage<MedicineStockVO> stockPage(long page, long size, String keyword,
                                            Boolean warnOnly, String risk) {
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

        if (StringUtils.hasText(risk)) {
            List<MedicineStockVO> filtered = toStockVOs(medicineMapper.selectList(wrapper)).stream()
                    .filter(item -> switch (risk) {
                        case "near" -> item.nearExpiryCount() > 0;
                        case "expired" -> item.expiredCount() > 0;
                        default -> true;
                    })
                    .toList();
            int from = (int) Math.max(0, Math.min((page - 1) * size, filtered.size()));
            int to = (int) Math.max(from, Math.min(page * size, filtered.size()));
            Page<MedicineStockVO> result = new Page<>(page, size, filtered.size());
            result.setRecords(filtered.subList(from, to));
            return result;
        }

        IPage<Medicine> result = medicineMapper.selectPage(new Page<>(page, size), wrapper);
        List<Medicine> records = result.getRecords();
        List<MedicineStockVO> items = toStockVOs(records);
        Map<Long, MedicineStockVO> mapped = items.stream()
                .collect(Collectors.toMap(MedicineStockVO::id, Function.identity()));
        return result.convert(m -> mapped.get(m.getId()));
    }

    public Map<String, Object> stockSummary() {
        List<MedicineStockVO> items = toStockVOs(medicineMapper.selectList(
                Wrappers.<Medicine>lambdaQuery().orderByAsc(Medicine::getMedCode)));
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("lowStock", items.stream().filter(MedicineStockVO::warn).count());
        summary.put("nearExpiry", items.stream().filter(item -> item.nearExpiryCount() > 0).count());
        summary.put("expired", items.stream().filter(item -> item.expiredCount() > 0).count());
        return summary;
    }

    private List<MedicineStockVO> toStockVOs(List<Medicine> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        LocalDate today = LocalDate.now();
        LocalDate nearLine = today.plusDays(NEAR_EXPIRY_DAYS);
        Map<Long, List<MedicineBatch>> batchMap = batchMapper.selectList(
                        Wrappers.<MedicineBatch>lambdaQuery()
                        .in(MedicineBatch::getMedicineId, records.stream().map(Medicine::getId).toList()))
                .stream().collect(Collectors.groupingBy(MedicineBatch::getMedicineId));

        return records.stream().map(m -> {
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
        }).toList();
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
        auditLogService.record("PHARMACY", "STOCK_IN", "MEDICINE_BATCH", batchId,
                batchNo, operatorId, "药品批次入库",
                "药品库存：" + medicine.getStockTotal(),
                "药品库存：" + (medicine.getStockTotal() + dto.quantity())
                        + "；本批增加：" + dto.quantity());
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

    public List<Map<String, Object>> traceByBatch(String batchNo) {
        List<DispenseDetail> details = dispenseDetailMapper.selectList(
                Wrappers.<DispenseDetail>lambdaQuery().eq(DispenseDetail::getBatchNo, batchNo)
                        .orderByDesc(DispenseDetail::getDispensedTime));
        if (details.isEmpty()) return List.of();
        Map<Long, PrescriptionItem> items = itemMapper.selectBatchIds(
                        details.stream().map(DispenseDetail::getPrescriptionItemId).distinct().toList())
                .stream().collect(Collectors.toMap(PrescriptionItem::getId, Function.identity()));
        List<Long> presIds = items.values().stream().map(PrescriptionItem::getPresId).distinct().toList();
        Map<Long, Prescription> presMap = presMapper.selectBatchIds(presIds).stream()
                .collect(Collectors.toMap(Prescription::getId, Function.identity()));
        Map<Long, Patient> patients = patientMapper.selectBatchIds(
                        presMap.values().stream().map(Prescription::getPatientId).distinct().toList())
                .stream().collect(Collectors.toMap(Patient::getId, Function.identity()));
        List<Map<String, Object>> result = new ArrayList<>();
        for (DispenseDetail detail : details) {
            PrescriptionItem item = items.get(detail.getPrescriptionItemId());
            Prescription pres = item == null ? null : presMap.get(item.getPresId());
            Patient patient = pres == null ? null : patients.get(pres.getPatientId());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", detail.getId()); row.put("batchNo", detail.getBatchNo());
            row.put("presNo", pres == null ? null : pres.getPresNo());
            String name = patient == null ? null : patient.getName();
            row.put("patientName", name == null || name.isBlank() ? null
                    : name.substring(0, 1) + "*".repeat(Math.max(1, name.length() - 1)));
            String phone = patient == null ? null : patient.getPhone();
            row.put("patientPhone", phone == null || phone.length() < 4 ? null : "****" + phone.substring(phone.length() - 4));
            row.put("quantity", detail.getQuantity()); row.put("returnedQuantity", detail.getReturnedQuantity());
            row.put("status", detail.getStatus()); row.put("dispensedTime", detail.getDispensedTime());
            result.add(row);
        }
        return result;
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

    private Map<Long, DispenseRisk> dispenseRisks(List<Prescription> prescriptions) {
        List<PrescriptionItem> items = itemMapper.selectList(
                Wrappers.<PrescriptionItem>lambdaQuery()
                        .in(PrescriptionItem::getPresId,
                                prescriptions.stream().map(Prescription::getId).toList()));
        if (items.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, List<PrescriptionItem>> byPrescription = items.stream()
                .collect(Collectors.groupingBy(PrescriptionItem::getPresId));
        List<Long> medicineIds = items.stream().map(PrescriptionItem::getMedicineId)
                .filter(Objects::nonNull).distinct().toList();
        LocalDate today = LocalDate.now();
        LocalDate nearLine = today.plusDays(NEAR_EXPIRY_DAYS);
        List<MedicineBatch> usableBatches = batchMapper.selectList(
                Wrappers.<MedicineBatch>lambdaQuery()
                        .in(MedicineBatch::getMedicineId, medicineIds)
                        .gt(MedicineBatch::getQuantity, 0)
                        .ge(MedicineBatch::getExpireDate, today));
        Map<Long, Integer> available = usableBatches.stream().collect(Collectors.groupingBy(
                MedicineBatch::getMedicineId, Collectors.summingInt(MedicineBatch::getQuantity)));
        Map<Long, Boolean> hasNearExpiry = usableBatches.stream().collect(Collectors.toMap(
                MedicineBatch::getMedicineId,
                batch -> !batch.getExpireDate().isAfter(nearLine),
                Boolean::logicalOr));
        Map<Long, DispenseRisk> risks = new LinkedHashMap<>();
        for (Prescription prescription : prescriptions) {
            Map<Long, Integer> required = byPrescription
                    .getOrDefault(prescription.getId(), List.of()).stream()
                    .filter(item -> item.getMedicineId() != null && item.getQuantity() != null)
                    .collect(Collectors.groupingBy(PrescriptionItem::getMedicineId,
                            Collectors.summingInt(PrescriptionItem::getQuantity)));
            boolean shortage = required.entrySet().stream()
                    .anyMatch(entry -> available.getOrDefault(entry.getKey(), 0) < entry.getValue());
            boolean nearExpiry = required.keySet().stream()
                    .anyMatch(medicineId -> hasNearExpiry.getOrDefault(medicineId, false));
            risks.put(prescription.getId(), new DispenseRisk(shortage, nearExpiry));
        }
        return risks;
    }

    private DispenseQueueVO toQueueVO(Prescription pres, Patient patient, Employee doctor,
                                      long itemCount, DispenseRisk risk) {
        return new DispenseQueueVO(pres.getId(), pres.getPresNo(), pres.getRegId(),
                patient == null ? null : patient.getName(),
                doctor == null ? null : doctor.getName(),
                pres.getDiagnosis(), pres.getTotalAmount(), pres.getStatus(),
                (int) itemCount,
                risk != null && risk.shortage(),
                risk != null && risk.nearExpiry(),
                pres.getCreateTime());
    }

    private record DispenseRisk(boolean shortage, boolean nearExpiry) {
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
