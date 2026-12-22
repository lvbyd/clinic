package com.clinic.module.registration.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.audit.service.AuditLogService;
import com.clinic.module.basic.dto.PatientDTO;
import com.clinic.module.basic.entity.Department;
import com.clinic.module.basic.entity.Employee;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.DepartmentMapper;
import com.clinic.module.basic.mapper.EmployeeMapper;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.basic.service.PatientService;
import com.clinic.module.registration.dto.DeptOptionVO;
import com.clinic.module.registration.dto.PatientBriefVO;
import com.clinic.module.registration.dto.RegistrationDTO;
import com.clinic.module.registration.dto.RegistrationVO;
import com.clinic.module.registration.entity.Registration;
import com.clinic.module.registration.mapper.RegistrationMapper;
import com.clinic.module.schedule.dto.DoctorScheduleVO;
import com.clinic.module.schedule.dto.SlotInfo;
import com.clinic.module.schedule.entity.Schedule;
import com.clinic.module.schedule.mapper.ScheduleMapper;
import com.clinic.module.schedule.service.ScheduleService;
import com.clinic.module.charge.service.ChargeService;
import com.clinic.module.clinic.support.VisitStatuses;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class RegistrationService {

    private static final DateTimeFormatter NO_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final RegistrationMapper mapper;
    private final PatientMapper patientMapper;
    private final EmployeeMapper employeeMapper;
    private final DepartmentMapper departmentMapper;
    private final ScheduleMapper scheduleMapper;
    private final ScheduleService scheduleService;
    private final PatientService patientService;
    private final ChargeService chargeService;
    private final RegistrationLifecycleService lifecycleService;
    private final AuditLogService auditLogService;

    public RegistrationService(RegistrationMapper mapper, PatientMapper patientMapper,
                               EmployeeMapper employeeMapper, DepartmentMapper departmentMapper,
                               ScheduleMapper scheduleMapper, ScheduleService scheduleService,
                               PatientService patientService, ChargeService chargeService,
                               RegistrationLifecycleService lifecycleService,
                               AuditLogService auditLogService) {
        this.mapper = mapper;
        this.patientMapper = patientMapper;
        this.employeeMapper = employeeMapper;
        this.departmentMapper = departmentMapper;
        this.scheduleMapper = scheduleMapper;
        this.scheduleService = scheduleService;
        this.patientService = patientService;
        this.chargeService = chargeService;
        this.lifecycleService = lifecycleService;
        this.auditLogService = auditLogService;
    }

    public IPage<RegistrationVO> page(long page, long size, String keyword, Integer visitStatus,
                                      LocalDate date, Boolean checkinPending, Boolean cancelPending) {
        lifecycleService.expirePaymentDue();
        lifecycleService.expireDue();
        var wrapper = Wrappers.<Registration>lambdaQuery();
        if (Boolean.TRUE.equals(checkinPending)) {
            wrapper.eq(Registration::getVisitStatus, VisitStatuses.WAITING)
                    .isNull(Registration::getCheckinTime)
                    .ge(Registration::getValidUntil, LocalDateTime.now())
                    .inSql(Registration::getScheduleId,
                            "SELECT id FROM schedule WHERE deleted=0 AND work_date<=CURDATE()");
        } else if (Boolean.TRUE.equals(cancelPending)) {
            LocalDate cancelDate = date == null ? LocalDate.now() : date;
            LocalDateTime start = cancelDate.atStartOfDay();
            wrapper.eq(Registration::getVisitStatus, VisitStatuses.CANCELLED)
                    .ge(Registration::getCancelTime, start)
                    .lt(Registration::getCancelTime, start.plusDays(1))
                    .inSql(Registration::getId, """
                            SELECT reg_id FROM charge WHERE deleted=0 AND pres_id IS NULL
                              AND exam_order_id IS NULL AND pay_status=2 AND reg_fee>0
                            """);
        } else if (visitStatus != null) {
            wrapper.eq(Registration::getVisitStatus, visitStatus);
        }
        if (date != null && !Boolean.TRUE.equals(checkinPending) && !Boolean.TRUE.equals(cancelPending)) {
            wrapper.apply("schedule_id IN (SELECT id FROM schedule WHERE deleted=0 AND work_date={0})", date);
        }
        if (StringUtils.hasText(keyword)) {
            List<Long> patientIds = patientMapper.selectList(Wrappers.<Patient>lambdaQuery()
                            .like(Patient::getName, keyword)
                            .or().like(Patient::getPhone, keyword)
                            .or().like(Patient::getIdCard, keyword))
                    .stream().map(Patient::getId).toList();
            wrapper.and(q -> {
                q.like(Registration::getRegNo, keyword);
                if (!patientIds.isEmpty()) {
                    q.or().in(Registration::getPatientId, patientIds);
                }
            });
        }
        wrapper.orderByDesc(Registration::getRegTime).orderByDesc(Registration::getId);

        IPage<Registration> result = mapper.selectPage(new Page<>(page, size), wrapper);
        List<Registration> records = result.getRecords();
        if (records.isEmpty()) {
            return result.convert(e -> toVO(e, null, null, null, null));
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
        return result.convert(e -> toVO(e, patients.get(e.getPatientId()),
                doctors.get(e.getDoctorId()), depts.get(e.getDeptId()),
                schedules.get(e.getScheduleId())));
    }

    public RegistrationVO get(Long id) {
        Registration entity = require(id);
        return toVO(entity, patientMapper.selectById(entity.getPatientId()),
                employeeMapper.selectById(entity.getDoctorId()),
                departmentMapper.selectById(entity.getDeptId()),
                scheduleMapper.selectById(entity.getScheduleId()));
    }

    @Transactional
    public RegistrationVO create(RegistrationDTO dto, Long operatorId) {
        Patient patient = patientMapper.selectById(dto.patientId());
        if (patient == null) {
            throw new BizException(ErrorCode.BIZ_ERROR, "患者不存在");
        }
        long duplicated = mapper.selectCount(Wrappers.<Registration>lambdaQuery()
                .eq(Registration::getPatientId, dto.patientId())
                .eq(Registration::getScheduleId, dto.scheduleId())
                .eq(Registration::getActiveFlag, 1));
        if (duplicated > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该患者本次号源已挂号，请勿重复挂号");
        }

        SlotInfo slot = scheduleService.occupy(dto.scheduleId());
        Registration entity = new Registration();
        entity.setRegNo(nextRegNo());
        entity.setPatientId(patient.getId());
        entity.setDoctorId(slot.doctorId());
        entity.setDeptId(slot.deptId());
        entity.setScheduleId(slot.scheduleId());
        entity.setRegFee(slot.regFee());
        entity.setSource(dto.source() == null ? 1 : dto.source());
        entity.setVisitStatus(1);
        entity.setActiveFlag(1);
        LocalDateTime regTime = LocalDateTime.now();
        entity.setRegTime(regTime);
        if (entity.getRegFee() == null || entity.getRegFee().signum() <= 0) {
            entity.setValidUntil(RegistrationLifecycleService.validUntil(slot.workDate()));
            entity.setPaymentDeadline(null);
        } else {
            entity.setValidUntil(null);
            entity.setPaymentDeadline(lifecycleService.paymentDeadline(regTime));
        }
        entity.setRescheduleCount(0);
        entity.setOperatorId(operatorId);
        mapper.insert(entity);
        chargeService.createRegistrationCharge(entity);
        return toVO(entity, patient, employeeMapper.selectById(slot.doctorId()),
                departmentMapper.selectById(slot.deptId()), scheduleMapper.selectById(slot.scheduleId()));
    }

    @Transactional
    public void cancel(Long id, String reason, Long operatorId) {
        lifecycleService.expirePaymentDue();
        lifecycleService.expireDue();
        Registration entity = require(id);
        if (entity.getVisitStatus() != 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "只有待接诊的挂号可以退号");
        }
        var update = Wrappers.<Registration>lambdaUpdate()
                .eq(Registration::getId, id)
                .eq(Registration::getVisitStatus, 1)
                .set(Registration::getVisitStatus, 5)
                .set(Registration::getActiveFlag, null)
                .set(Registration::getCancelTime, LocalDateTime.now())
                .set(Registration::getCancelReason, reason)
                .set(Registration::getOperatorId, operatorId);
        if (mapper.update(null, update) == 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "退号失败，请刷新后重试");
        }
        scheduleService.release(entity.getScheduleId());
        chargeService.cancelRegistrationCharge(id, reason, operatorId);
    }

    /**
     * 患者在本挂号仍在有效期内时，将已爽约的原挂号改到同科室未来号源。
     * 原号源与新号源均在事务内用状态条件和乐观锁处理，任一步失败都会整体回滚。
     */
    @Transactional
    public Registration reschedule(Long id, Long patientId, Long scheduleId, Long operatorId) {
        Registration original = mapper.selectByIdForUpdate(id);
        if (original == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "挂号记录不存在");
        }
        if (!original.getPatientId().equals(patientId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "该挂号不属于当前就诊人");
        }
        LocalDateTime now = LocalDateTime.now();
        Schedule oldSchedule = scheduleMapper.selectById(original.getScheduleId());
        if (oldSchedule == null) {
            throw new BizException(ErrorCode.BIZ_ERROR, "原挂号号源不存在，无法改期");
        }
        if (original.getValidUntil() == null) {
            if (original.getPaymentDeadline() != null && !original.getPaymentDeadline().isAfter(now)) {
                throw new BizException(ErrorCode.BIZ_ERROR, "挂号已超时取消，请重新挂号");
            }
            throw new BizException(ErrorCode.BIZ_ERROR, "请先缴纳挂号费，未缴挂号不能改期");
        }
        if (Integer.valueOf(VisitStatuses.EXPIRED).equals(original.getVisitStatus())
                || RegistrationLifecycleService.isExpired(original, now)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "挂号已过期，请重新挂号");
        }
        if (!Integer.valueOf(VisitStatuses.WAITING).equals(original.getVisitStatus())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "只有待就诊的爽约挂号可以改期");
        }
        if (original.getCheckinTime() != null) {
            throw new BizException(ErrorCode.BIZ_ERROR, "已签到挂号不能改期");
        }
        if (oldSchedule.getWorkDate() == null || !oldSchedule.getWorkDate().isBefore(now.toLocalDate())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "只有原号源日期已过的爽约挂号可以改期");
        }
        int reschedules = original.getRescheduleCount() == null ? 0 : original.getRescheduleCount();
        if (reschedules >= 2) {
            throw new BizException(ErrorCode.BIZ_ERROR, "每个挂号最多改期 2 次，已达上限");
        }
        Schedule selected = scheduleId == null ? null : scheduleMapper.selectById(scheduleId);
        if (selected == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "改期号源不存在");
        }
        if (!original.getDeptId().equals(selected.getDeptId())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "改期只能选择原科室的未来号源");
        }
        if (selected.getWorkDate() == null || !selected.getWorkDate().isAfter(now.toLocalDate())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "请选择明天及以后的未来号源");
        }
        long duplicate = mapper.selectCount(Wrappers.<Registration>lambdaQuery()
                .eq(Registration::getPatientId, patientId)
                .eq(Registration::getScheduleId, selected.getId())
                .eq(Registration::getActiveFlag, 1)
                .ne(Registration::getId, id));
        if (duplicate > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "当前就诊人已占用该号源，请选择其他时段");
        }

        scheduleService.release(original.getScheduleId());
        SlotInfo slot = scheduleService.occupy(selected.getId());
        LocalDateTime validUntil = RegistrationLifecycleService.validUntil(slot.workDate());
        int updated = mapper.update(null, Wrappers.<Registration>lambdaUpdate()
                .eq(Registration::getId, id)
                .eq(Registration::getVisitStatus, VisitStatuses.WAITING)
                .eq(Registration::getScheduleId, original.getScheduleId())
                .eq(Registration::getRescheduleCount, reschedules)
                .gt(Registration::getValidUntil, now)
                .set(Registration::getDoctorId, slot.doctorId())
                .set(Registration::getDeptId, slot.deptId())
                .set(Registration::getScheduleId, slot.scheduleId())
                .set(Registration::getValidUntil, validUntil)
                .set(Registration::getRescheduleCount, reschedules + 1)
                .set(Registration::getCheckinTime, null)
                .set(Registration::getQueueNo, null)
                .set(Registration::getCallStatus, 0)
                .set(Registration::getCallTime, null)
                .set(Registration::getOperatorId, operatorId));
        if (updated == 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "挂号状态已变化，请刷新后重试");
        }
        auditLogService.record("REGISTRATION", "RESCHEDULE", "REGISTRATION", id,
                original.getRegNo(), operatorId,
                "患者改期；原号源：" + oldSchedule.getWorkDate() + " " + oldSchedule.getTimeSlot()
                        + "；新号源：" + slot.workDate() + " " + slot.timeSlot(),
                "医生ID=" + original.getDoctorId() + "；号源ID=" + original.getScheduleId()
                        + "；有效期至=" + original.getValidUntil() + "；已改期=" + reschedules + "次",
                "医生ID=" + slot.doctorId() + "；号源ID=" + slot.scheduleId()
                        + "；有效期至=" + validUntil + "；已改期=" + (reschedules + 1) + "次");
        return mapper.selectById(id);
    }

    public List<PatientBriefVO> searchPatients(String keyword) {
        if (!StringUtils.hasText(keyword)) {
            return List.of();
        }
        return patientMapper.selectList(Wrappers.<Patient>lambdaQuery()
                        .like(Patient::getName, keyword)
                        .or().like(Patient::getPhone, keyword)
                        .or().like(Patient::getIdCard, keyword)
                        .orderByDesc(Patient::getId)
                        .last("LIMIT 10"))
                .stream()
                .map(p -> new PatientBriefVO(p.getId(), p.getName(), p.getGender(), p.getBirthday(),
                        p.getIdCard(), p.getPhone(), p.getAllergyHistory()))
                .toList();
    }

    public Long createPatient(PatientDTO dto) {
        return patientService.create(dto);
    }

    public List<DeptOptionVO> departments() {
        return departmentMapper.selectList(Wrappers.<Department>lambdaQuery()
                        .eq(Department::getCanReg, 1)
                        .eq(Department::getStatus, 1)
                        .orderByAsc(Department::getSortNo))
                .stream()
                .map(d -> new DeptOptionVO(d.getId(), d.getDeptName(), d.getLocation()))
                .toList();
    }

    public List<DoctorScheduleVO> available(Long deptId, LocalDate date) {
        return scheduleService.available(deptId, date);
    }

    public Map<String, Object> todaySummary() {
        return summary(LocalDate.now());
    }

    public Map<String, Object> summary(LocalDate date) {
        lifecycleService.expirePaymentDue();
        lifecycleService.expireDue();
        LocalDate target = date == null ? LocalDate.now() : date;
        String scheduleScope = "schedule_id IN (SELECT id FROM schedule WHERE deleted=0 AND work_date={0})";
        long total = mapper.selectCount(Wrappers.<Registration>lambdaQuery()
                .apply(scheduleScope, target)
                .notIn(Registration::getVisitStatus, 5, 6));
        long waiting = mapper.selectCount(Wrappers.<Registration>lambdaQuery()
                .apply(scheduleScope, target)
                .eq(Registration::getVisitStatus, 1));
        long cancelled = mapper.selectCount(Wrappers.<Registration>lambdaQuery()
                .apply(scheduleScope, target)
                .eq(Registration::getVisitStatus, 5));
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("total", total);
        summary.put("waiting", waiting);
        summary.put("cancelled", cancelled);
        return summary;
    }

    private Registration require(Long id) {
        Registration entity = mapper.selectById(id);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "挂号记录不存在");
        }
        return entity;
    }

    private String nextRegNo() {
        return "R" + LocalDateTime.now().format(NO_FORMAT)
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }

    private RegistrationVO toVO(Registration entity, Patient patient, Employee doctor,
                                Department dept, Schedule schedule) {
        return new RegistrationVO(entity.getId(), entity.getRegNo(), entity.getPatientId(),
                patient == null ? null : patient.getName(),
                patient == null ? null : patient.getGender(),
                patient == null ? null : patient.getPhone(),
                patient == null ? null : patient.getIdCard(),
                patient == null ? null : patient.getAllergyHistory(),
                entity.getDoctorId(), doctor == null ? null : doctor.getName(),
                entity.getDeptId(), dept == null ? null : dept.getDeptName(),
                entity.getScheduleId(), schedule == null ? null : schedule.getWorkDate(),
                schedule == null ? null : schedule.getTimeSlot(), entity.getRegFee(),
                entity.getSource(), VisitStatuses.canonical(entity.getVisitStatus()), entity.getRegTime(),
                entity.getCancelTime(), entity.getCancelReason(),
                entity.getFollowUpOfRegId(), entity.getFollowUpReason(), entity.getCompletedTime(),
                entity.getValidUntil(), entity.getRescheduleCount(), entity.getPaymentDeadline(),
                entity.getCheckinTime(), entity.getQueueNo());
    }
}
