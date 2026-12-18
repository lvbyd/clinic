package com.clinic.module.clinic.service;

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
import com.clinic.module.clinic.dto.MedicineOptionVO;
import com.clinic.module.clinic.dto.PrescriptionDTO;
import com.clinic.module.clinic.dto.PrescriptionItemVO;
import com.clinic.module.clinic.dto.PrescriptionVO;
import com.clinic.module.clinic.dto.QueueVO;
import com.clinic.module.clinic.dto.VisitVO;
import com.clinic.module.clinic.dto.VisitCompletionVO;
import com.clinic.module.clinic.entity.Prescription;
import com.clinic.module.clinic.entity.PrescriptionItem;
import com.clinic.module.clinic.entity.VisitCompletionLog;
import com.clinic.module.clinic.mapper.PrescriptionItemMapper;
import com.clinic.module.clinic.mapper.PrescriptionMapper;
import com.clinic.module.clinic.mapper.VisitCompletionLogMapper;
import com.clinic.module.clinic.support.VisitDoctorGuard;
import com.clinic.module.clinic.support.VisitStatuses;
import com.clinic.module.registration.entity.Registration;
import com.clinic.module.registration.mapper.RegistrationMapper;
import com.clinic.module.schedule.entity.Schedule;
import com.clinic.module.schedule.mapper.ScheduleMapper;
import com.clinic.security.LoginUser;
import com.clinic.module.record.entity.MedicalRecord;
import com.clinic.module.record.mapper.MedicalRecordMapper;
import com.clinic.module.record.service.MedicalRecordService;
import com.clinic.module.patient.service.PatientExperienceService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ClinicService {

    private static final DateTimeFormatter NO_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final PrescriptionMapper presMapper;
    private final PrescriptionItemMapper itemMapper;
    private final RegistrationMapper registrationMapper;
    private final PatientMapper patientMapper;
    private final EmployeeMapper employeeMapper;
    private final DepartmentMapper departmentMapper;
    private final MedicineMapper medicineMapper;
    private final ScheduleMapper scheduleMapper;
    private final MedicalRecordMapper recordMapper;
    private final MedicalRecordService recordService;
    private final PatientExperienceService experienceService;
    private final AuditLogService auditLogService;
    private final VisitDoctorGuard doctorGuard;
    private final VisitCompletionLogMapper completionLogMapper;
    private final ReportReminderService reportReminderService;

    public ClinicService(PrescriptionMapper presMapper, PrescriptionItemMapper itemMapper,
                         RegistrationMapper registrationMapper, PatientMapper patientMapper,
                         EmployeeMapper employeeMapper, DepartmentMapper departmentMapper,
                         MedicineMapper medicineMapper, ScheduleMapper scheduleMapper,
                         MedicalRecordMapper recordMapper, MedicalRecordService recordService,
                         PatientExperienceService experienceService, AuditLogService auditLogService,
                         VisitDoctorGuard doctorGuard, VisitCompletionLogMapper completionLogMapper,
                         ReportReminderService reportReminderService) {
        this.presMapper = presMapper;
        this.itemMapper = itemMapper;
        this.registrationMapper = registrationMapper;
        this.patientMapper = patientMapper;
        this.employeeMapper = employeeMapper;
        this.departmentMapper = departmentMapper;
        this.medicineMapper = medicineMapper;
        this.scheduleMapper = scheduleMapper;
        this.recordMapper = recordMapper;
        this.recordService = recordService;
        this.experienceService = experienceService;
        this.auditLogService = auditLogService;
        this.doctorGuard = doctorGuard;
        this.completionLogMapper = completionLogMapper;
        this.reportReminderService = reportReminderService;
    }

    public IPage<QueueVO> queue(long page, long size, Integer visitStatus, Long deptId,
                                LocalDate date, LoginUser user) {
        Long selfDoctor = doctorIdOf(user);
        var wrapper = Wrappers.<Registration>lambdaQuery();
        LocalDate day = date == null ? LocalDate.now() : date;
        var scheduleQuery = Wrappers.<Schedule>lambdaQuery().eq(Schedule::getWorkDate, day);
        if (selfDoctor != null) {
            scheduleQuery.eq(Schedule::getDoctorId, selfDoctor);
        }
        List<Long> dayScheduleIds = scheduleMapper.selectList(scheduleQuery).stream()
                .map(Schedule::getId).toList();
        if (visitStatus != null) {
            wrapper.eq(Registration::getVisitStatus, visitStatus);
        } else {
            wrapper.in(Registration::getVisitStatus, 1, 2);
        }
        wrapper.in(Registration::getScheduleId,
                dayScheduleIds.isEmpty() ? List.of(-1L) : dayScheduleIds);
        if (deptId != null) {
            wrapper.eq(Registration::getDeptId, deptId);
        }
        if (selfDoctor != null) {
            wrapper.eq(Registration::getDoctorId, selfDoctor);
        }
        wrapper.orderByAsc(Registration::getRegTime).orderByAsc(Registration::getId);

        IPage<Registration> result = registrationMapper.selectPage(new Page<>(page, size), wrapper);
        List<Registration> records = result.getRecords();
        if (records.isEmpty()) {
            return result.convert(r -> toQueueVO(r, null, null, null, null, user));
        }
        Map<Long, Patient> patients = patientMapper.selectBatchIds(
                        records.stream().map(Registration::getPatientId).distinct().toList())
                .stream().collect(Collectors.toMap(Patient::getId, Function.identity()));
        Map<Long, Employee> doctors = employeeMapper.selectBatchIds(
                        records.stream().map(Registration::getDoctorId).distinct().toList())
                .stream().collect(Collectors.toMap(Employee::getId, Function.identity()));
        Map<Long, Department> depts = departmentMapper.selectBatchIds(
                        records.stream().map(Registration::getDeptId).distinct().toList())
                .stream().collect(Collectors.toMap(Department::getId, Function.identity()));
        Map<Long, Schedule> schedules = scheduleMapper.selectBatchIds(
                        records.stream().map(Registration::getScheduleId).distinct().toList())
                .stream().collect(Collectors.toMap(Schedule::getId, Function.identity()));
        return result.convert(r -> toQueueVO(r, patients.get(r.getPatientId()),
                doctors.get(r.getDoctorId()), depts.get(r.getDeptId()), schedules.get(r.getScheduleId()), user));
    }

    @Transactional
    public VisitVO visit(Long regId, LoginUser user) {
        Registration reg = requireReg(regId);
        reportReminderService.markReviewedForOwner(reg, user);
        QueueVO queue = toQueueVO(reg, patientMapper.selectById(reg.getPatientId()),
                employeeMapper.selectById(reg.getDoctorId()),
                departmentMapper.selectById(reg.getDeptId()),
                scheduleMapper.selectById(reg.getScheduleId()), user);
        List<Prescription> current = presMapper.selectList(Wrappers.<Prescription>lambdaQuery()
                .eq(Prescription::getRegId, regId)
                .orderByDesc(Prescription::getId));
        List<Prescription> recentHistory = presMapper.selectList(Wrappers.<Prescription>lambdaQuery()
                .eq(Prescription::getPatientId, reg.getPatientId())
                .ne(Prescription::getRegId, regId)
                .orderByDesc(Prescription::getId)
                .last("LIMIT 5"));
        VisitCompletionLog completionLog = completionLogMapper.selectOne(
                Wrappers.<VisitCompletionLog>lambdaQuery().eq(VisitCompletionLog::getRegId, regId).last("LIMIT 1"));
        VisitCompletionVO completion = completionLog == null ? null
                : new VisitCompletionVO(completionLog.getRegId(), completionLog.getCompletedTime(),
                Integer.valueOf(1).equals(completionLog.getAcknowledgedUnreported()),
                Integer.valueOf(1).equals(completionLog.getAcknowledgedUnpaid()),
                completionLog.getUnreportedSnapshot(), completionLog.getUnpaidSnapshot(),
                completionLog.getTotalUnpaid());
        return new VisitVO(queue, load(current), load(recentHistory),
                recordService.current(regId, user),
                recordService.recentForDoctor(reg.getPatientId(), user),
                doctorGuard.isAssignedDoctor(reg, user), completion);
    }

    @Transactional
    public void start(Long regId, LoginUser user) {
        Registration reg = requireReg(regId);
        doctorGuard.requireAssignedDoctor(reg, user);
        if (VisitStatuses.isInProgress(reg.getVisitStatus())) {
            if (!VisitStatuses.canonical(reg.getVisitStatus()).equals(reg.getVisitStatus())) {
                registrationMapper.update(null, Wrappers.<Registration>lambdaUpdate()
                        .eq(Registration::getId, regId)
                        .in(Registration::getVisitStatus, 3, 8)
                        .set(Registration::getVisitStatus, VisitStatuses.IN_PROGRESS));
            }
            recordService.ensureDraft(regId, user);
            return;
        }
        if (!Integer.valueOf(VisitStatuses.WAITING).equals(reg.getVisitStatus())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该挂号当前不是待接诊状态，无法开始接诊");
        }
        var update = Wrappers.<Registration>lambdaUpdate()
                .eq(Registration::getId, regId)
                .eq(Registration::getVisitStatus, 1)
                .set(Registration::getVisitStatus, 2);
        if (registrationMapper.update(null, update) == 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "挂号状态已变更，请刷新后重试");
        }
        recordService.ensureDraft(regId, user);
    }

    @Transactional
    public Long prescribe(PrescriptionDTO dto, LoginUser user) {
        Registration reg = requireReg(dto.regId());
        doctorGuard.requireAssignedDoctor(reg, user);
        if (Integer.valueOf(VisitStatuses.WAITING).equals(reg.getVisitStatus())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "请先开始接诊再开方");
        }
        if (!VisitStatuses.isInProgress(reg.getVisitStatus())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "只有正在接诊的挂号可以开方");
        }
        if (dto.items() == null || dto.items().isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请至少添加一种药品");
        }

        List<Long> medicineIds = dto.items().stream()
                .map(PrescriptionDTO.PrescriptionItemDTO::medicineId).distinct().toList();
        Map<Long, Medicine> medicines = medicineMapper.selectBatchIds(medicineIds).stream()
                .collect(Collectors.toMap(Medicine::getId, Function.identity()));

        BigDecimal total = BigDecimal.ZERO;
        List<PrescriptionItem> items = new ArrayList<>();
        for (PrescriptionDTO.PrescriptionItemDTO dtoItem : dto.items()) {
            Medicine medicine = medicines.get(dtoItem.medicineId());
            if (medicine == null) {
                throw new BizException(ErrorCode.BIZ_ERROR, "药品不存在或已下架");
            }
            if (medicine.getStatus() != 1) {
                throw new BizException(ErrorCode.BIZ_ERROR, "药品「" + medicine.getMedName() + "」已停用");
            }
            int quantity = dtoItem.quantity() == null ? 1 : dtoItem.quantity();
            if (quantity < 1) {
                throw new BizException(ErrorCode.PARAM_ERROR, "药品数量必须大于 0");
            }
            BigDecimal price = medicine.getPrice() == null ? BigDecimal.ZERO : medicine.getPrice();
            BigDecimal subtotal = price.multiply(BigDecimal.valueOf(quantity))
                    .setScale(2, RoundingMode.HALF_UP);
            total = total.add(subtotal);

            PrescriptionItem item = new PrescriptionItem();
            item.setMedicineId(medicine.getId());
            item.setMedicineName(medicine.getMedName());
            item.setSpec(medicine.getSpec());
            item.setQuantity(quantity);
            item.setUnitPrice(price);
            item.setDosage(dtoItem.dosage());
            item.setFrequency(dtoItem.frequency());
            item.setDays(dtoItem.days());
            item.setSubtotal(subtotal);
            items.add(item);
        }

        Prescription pres = new Prescription();
        pres.setPresNo(nextPresNo());
        pres.setRegId(reg.getId());
        pres.setPatientId(reg.getPatientId());
        pres.setDoctorId(reg.getDoctorId());
        MedicalRecord record = recordMapper.selectOne(Wrappers.<MedicalRecord>lambdaQuery()
                .eq(MedicalRecord::getRegId, reg.getId()).last("LIMIT 1"));
        if (record == null) {
            recordService.ensureDraft(reg.getId(), user);
            record = recordMapper.selectOne(Wrappers.<MedicalRecord>lambdaQuery()
                    .eq(MedicalRecord::getRegId, reg.getId()).last("LIMIT 1"));
        }
        pres.setRecordId(record == null ? null : record.getId());
        pres.setDiagnosis(dto.diagnosis());
        pres.setAdvice(dto.advice());
        pres.setTotalAmount(total.setScale(2, RoundingMode.HALF_UP));
        pres.setStatus(1);
        presMapper.insert(pres);
        if (record != null) {
            record.setDiagnosis(dto.diagnosis());
            record.setAdvice(dto.advice());
            recordMapper.updateById(record);
        }

        for (PrescriptionItem item : items) {
            item.setPresId(pres.getId());
            itemMapper.insert(item);
        }

        auditLogService.record("CLINIC", "PRESCRIBE", "PRESCRIPTION", pres.getId(), pres.getPresNo(), user.getId(),
                "医生开具处方；挂号ID：" + reg.getId(),
                "挂号：" + reg.getRegNo() + "；无处方",
                "处方：" + pres.getPresNo() + "；状态：待缴费；金额：" + pres.getTotalAmount());
        try {
            Patient owner = patientMapper.selectById(reg.getPatientId());
            if (owner != null) experienceService.publish(owner.getUserId(), owner.getId(), "RX_PAY",
                    "处方待缴费", "处方 " + pres.getPresNo() + " 已开具，共 "
                            + items.size() + " 种药品，合计 ¥" + pres.getTotalAmount(),
                    "/patient/prescriptions", pres.getId());
        } catch (RuntimeException ignored) {
            // 消息写入失败不回滚处方主流程
        }
        return pres.getId();
    }

    public PrescriptionVO prescription(Long id) {
        Prescription pres = presMapper.selectById(id);
        if (pres == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "处方不存在");
        }
        return load(List.of(pres)).get(0);
    }

    public IPage<PrescriptionVO> page(long page, long size, Integer status, LocalDate date, LoginUser user) {
        Long selfDoctor = doctorIdOf(user);
        var wrapper = Wrappers.<Prescription>lambdaQuery();
        if (status != null) {
            wrapper.eq(Prescription::getStatus, status);
        }
        if (date != null) {
            LocalDateTime start = date.atStartOfDay();
            wrapper.ge(Prescription::getCreateTime, start).lt(Prescription::getCreateTime, start.plusDays(1));
        }
        if (selfDoctor != null) {
            wrapper.eq(Prescription::getDoctorId, selfDoctor);
        }
        wrapper.orderByDesc(Prescription::getId);
        IPage<Prescription> result = presMapper.selectPage(new Page<>(page, size), wrapper);
        List<Prescription> records = result.getRecords();
        if (records.isEmpty()) {
            return result.convert(p -> toVO(p, null, null, List.of()));
        }
        Map<Long, Patient> patients = patientMapper.selectBatchIds(
                        records.stream().map(Prescription::getPatientId).distinct().toList())
                .stream().collect(Collectors.toMap(Patient::getId, Function.identity()));
        Map<Long, Employee> doctors = employeeMapper.selectBatchIds(
                        records.stream().map(Prescription::getDoctorId).distinct().toList())
                .stream().collect(Collectors.toMap(Employee::getId, Function.identity()));
        return result.convert(p -> toVO(p, patients.get(p.getPatientId()),
                doctors.get(p.getDoctorId()), List.of()));
    }

    public List<MedicineOptionVO> medicines(String keyword) {
        var wrapper = Wrappers.<Medicine>lambdaQuery().eq(Medicine::getStatus, 1);
        if (StringUtils.hasText(keyword)) {
            wrapper.and(q -> q.like(Medicine::getMedName, keyword)
                    .or().like(Medicine::getGenericName, keyword)
                    .or().like(Medicine::getMedCode, keyword));
        }
        wrapper.orderByAsc(Medicine::getMedName).last("LIMIT 20");
        return medicineMapper.selectList(wrapper).stream()
                .map(m -> new MedicineOptionVO(m.getId(), m.getMedCode(), m.getMedName(), m.getSpec(),
                        m.getUnit(), m.getType(), m.getPrice(), m.getStockTotal()))
                .toList();
    }

    private List<PrescriptionVO> load(List<Prescription> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        List<Long> presIds = list.stream().map(Prescription::getId).toList();
        Map<Long, List<PrescriptionItem>> itemMap = itemMapper.selectList(
                        Wrappers.<PrescriptionItem>lambdaQuery().in(PrescriptionItem::getPresId, presIds))
                .stream().collect(Collectors.groupingBy(PrescriptionItem::getPresId,
                        LinkedHashMap::new, Collectors.toList()));
        Map<Long, Patient> patients = patientMapper.selectBatchIds(
                        list.stream().map(Prescription::getPatientId).distinct().toList())
                .stream().collect(Collectors.toMap(Patient::getId, Function.identity()));
        Map<Long, Employee> doctors = employeeMapper.selectBatchIds(
                        list.stream().map(Prescription::getDoctorId).distinct().toList())
                .stream().collect(Collectors.toMap(Employee::getId, Function.identity()));
        return list.stream().map(p -> toVO(p, patients.get(p.getPatientId()), doctors.get(p.getDoctorId()),
                itemMap.getOrDefault(p.getId(), Collections.emptyList()))).toList();
    }

    private Long doctorIdOf(LoginUser user) {
        if (user == null || !"doctor".equals(user.getRoleCode())) {
            return null;
        }
        Employee self = employeeMapper.selectOne(Wrappers.<Employee>lambdaQuery()
                .eq(Employee::getUserId, user.getId())
                .last("LIMIT 1"));
        if (self == null) {
            throw new BizException(ErrorCode.FORBIDDEN, "当前账号未绑定医生档案，请联系管理员");
        }
        return self.getId();
    }

    private Registration requireReg(Long regId) {
        Registration reg = regId == null ? null : registrationMapper.selectById(regId);
        if (reg == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "挂号记录不存在");
        }
        return reg;
    }

    private String nextPresNo() {
        return "P" + LocalDateTime.now().format(NO_FORMAT)
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }

    private QueueVO toQueueVO(Registration reg, Patient patient, Employee doctor,
                              Department dept, Schedule schedule, LoginUser user) {
        return new QueueVO(reg.getId(), reg.getRegNo(), reg.getPatientId(),
                patient == null ? null : patient.getName(),
                patient == null ? null : patient.getGender(),
                patient == null || patient.getBirthday() == null ? null
                        : Period.between(patient.getBirthday(), LocalDate.now()).getYears(),
                patient == null ? null : patient.getPhone(),
                patient == null ? null : patient.getIdCard(),
                patient == null ? null : patient.getAllergyHistory(),
                reg.getDoctorId(), doctor == null ? null : doctor.getName(),
                reg.getDeptId(), dept == null ? null : dept.getDeptName(),
                schedule == null ? null : schedule.getWorkDate(),
                schedule == null ? null : schedule.getTimeSlot(),
                VisitStatuses.canonical(reg.getVisitStatus()), reg.getRegTime(),
                doctorGuard.isAssignedDoctor(reg, user));
    }

    private PrescriptionVO toVO(Prescription pres, Patient patient, Employee doctor,
                                List<PrescriptionItem> items) {
        List<PrescriptionItemVO> itemVOs = items.stream()
                .map(i -> new PrescriptionItemVO(i.getMedicineId(), i.getMedicineName(), i.getSpec(),
                        i.getQuantity(), i.getUnitPrice(), i.getDosage(), i.getFrequency(),
                        i.getDays(), i.getSubtotal()))
                .toList();
        return new PrescriptionVO(pres.getId(), pres.getPresNo(), pres.getRegId(),
                patient == null ? null : patient.getName(),
                doctor == null ? null : doctor.getName(),
                pres.getDiagnosis(), pres.getAdvice(), pres.getTotalAmount(),
                pres.getStatus(), pres.getCreateTime(), itemVOs);
    }
}
