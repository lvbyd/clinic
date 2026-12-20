package com.clinic.module.clinic.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.audit.service.AuditLogService;
import com.clinic.module.basic.entity.Department;
import com.clinic.module.basic.entity.Employee;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.DepartmentMapper;
import com.clinic.module.basic.mapper.EmployeeMapper;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.charge.service.ChargeService;
import com.clinic.module.clinic.dto.ArrangeFollowUpDTO;
import com.clinic.module.clinic.dto.FollowUpOptionsVO;
import com.clinic.module.clinic.dto.FollowUpResultVO;
import com.clinic.module.clinic.dto.FollowUpSlotVO;
import com.clinic.module.clinic.support.VisitDoctorGuard;
import com.clinic.module.patient.service.PatientExperienceService;
import com.clinic.module.registration.entity.Registration;
import com.clinic.module.registration.mapper.RegistrationMapper;
import com.clinic.module.registration.service.RegistrationLifecycleService;
import com.clinic.module.schedule.entity.Schedule;
import com.clinic.module.schedule.mapper.ScheduleMapper;
import com.clinic.module.schedule.service.ScheduleService;
import com.clinic.security.LoginUser;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class FollowUpService {
    public static final int SOURCE_DOCTOR_FOLLOW_UP = 7;
    private static final DateTimeFormatter NO_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final RegistrationMapper registrationMapper;
    private final ScheduleMapper scheduleMapper;
    private final ScheduleService scheduleService;
    private final EmployeeMapper employeeMapper;
    private final DepartmentMapper departmentMapper;
    private final PatientMapper patientMapper;
    private final ChargeService chargeService;
    private final PatientExperienceService experienceService;
    private final AuditLogService auditLogService;
    private final VisitDoctorGuard doctorGuard;
    private final RegistrationLifecycleService registrationLifecycle;

    public FollowUpService(RegistrationMapper registrationMapper, ScheduleMapper scheduleMapper,
                           ScheduleService scheduleService, EmployeeMapper employeeMapper,
                           DepartmentMapper departmentMapper, PatientMapper patientMapper,
                           ChargeService chargeService, PatientExperienceService experienceService,
                           AuditLogService auditLogService, VisitDoctorGuard doctorGuard,
                           RegistrationLifecycleService registrationLifecycle) {
        this.registrationMapper = registrationMapper;
        this.scheduleMapper = scheduleMapper;
        this.scheduleService = scheduleService;
        this.employeeMapper = employeeMapper;
        this.departmentMapper = departmentMapper;
        this.patientMapper = patientMapper;
        this.chargeService = chargeService;
        this.experienceService = experienceService;
        this.auditLogService = auditLogService;
        this.doctorGuard = doctorGuard;
        this.registrationLifecycle = registrationLifecycle;
    }

    public FollowUpOptionsVO options(Long originalRegId, LoginUser user) {
        Registration original = requireRegistration(originalRegId);
        doctorGuard.requireAssignedDoctor(original, user);
        requireArrangeableOriginal(original);
        Registration existing = existingFollowUp(originalRegId);
        Schedule existingSchedule = existing == null ? null : scheduleMapper.selectById(existing.getScheduleId());
        LocalDate today = LocalDate.now();
        List<Schedule> schedules = scheduleMapper.selectList(Wrappers.<Schedule>lambdaQuery()
                .eq(Schedule::getDoctorId, original.getDoctorId())
                .ge(Schedule::getWorkDate, today)
                .ne(Schedule::getStatus, 3)
                .orderByAsc(Schedule::getWorkDate)
                .orderByAsc(Schedule::getTimeSlot));
        List<FollowUpSlotVO> slots = schedules.stream().map(schedule -> {
            boolean expired = isExpired(schedule, LocalDateTime.now());
            boolean full = schedule.getRemainNum() == null || schedule.getRemainNum() <= 0
                    || (schedule.getStatus() != null && schedule.getStatus() == 2);
            String reason = expired ? "号源已过期" : full ? "号源已满" : null;
            return new FollowUpSlotVO(schedule.getId(), schedule.getWorkDate(), schedule.getTimeSlot(),
                    schedule.getRegFee(), schedule.getRemainNum() == null ? 0 : schedule.getRemainNum(),
                    !expired && !full, reason);
        }).toList();
        List<LocalDate> dates = slots.stream().map(FollowUpSlotVO::workDate).distinct().toList();
        Employee doctor = employeeMapper.selectById(original.getDoctorId());
        Department department = departmentMapper.selectById(original.getDeptId());
        return new FollowUpOptionsVO(original.getId(), original.getRegNo(), original.getDoctorId(),
                doctor == null ? null : doctor.getName(),
                department == null ? null : department.getDeptName(), dates, slots,
                existing == null ? null : existing.getId(),
                existing == null ? null : existing.getRegNo(),
                existingSchedule == null ? null : existingSchedule.getWorkDate(),
                existingSchedule == null ? null : existingSchedule.getTimeSlot(),
                existing == null ? null : existing.getFollowUpReason());
    }

    @Transactional
    public FollowUpResultVO arrange(Long originalRegId, ArrangeFollowUpDTO dto, LoginUser user) {
        // 同一原挂号上的复诊安排串行化；后到请求会看到先提交的复诊并幂等返回。
        Registration original = requireRegistrationForUpdate(originalRegId);
        doctorGuard.requireAssignedDoctor(original, user);
        requireArrangeableOriginal(original);
        Registration existing = existingFollowUp(originalRegId);
        if (existing != null) {
            return toResult(existing, original, true);
        }
        Schedule selected = scheduleMapper.selectById(dto.scheduleId());
        if (selected == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "复诊号源不存在");
        }
        if (!original.getDoctorId().equals(selected.getDoctorId())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "只能选择该医生本人的排班号源");
        }
        if (isExpired(selected, LocalDateTime.now())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该复诊号源已过期，请选择其他时段");
        }
        long patientDuplicate = registrationMapper.selectCount(Wrappers.<Registration>lambdaQuery()
                .eq(Registration::getPatientId, original.getPatientId())
                .eq(Registration::getScheduleId, selected.getId())
                .eq(Registration::getActiveFlag, 1));
        if (patientDuplicate > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该患者已经占用此复诊号源，请勿重复提交");
        }
        // occupy 内使用乐观锁并给出已满、已过期等具体业务提示；失败时不会生成挂号。
        var slot = scheduleService.occupy(selected.getId());
        Registration created = new Registration();
        created.setRegNo("R" + LocalDateTime.now().format(NO_FORMAT)
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000)));
        created.setPatientId(original.getPatientId());
        created.setDoctorId(slot.doctorId());
        created.setDeptId(slot.deptId());
        created.setScheduleId(slot.scheduleId());
        created.setRegFee(slot.regFee());
        created.setSource(SOURCE_DOCTOR_FOLLOW_UP);
        created.setVisitStatus(1);
        created.setFollowUpOfRegId(original.getId());
        String reason = StringUtils.hasText(dto.reason()) ? dto.reason().trim() : null;
        created.setFollowUpReason(reason);
        created.setActiveFlag(1);
        LocalDateTime regTime = LocalDateTime.now();
        created.setRegTime(regTime);
        if (slot.regFee() == null || slot.regFee().signum() <= 0) {
            created.setValidUntil(RegistrationLifecycleService.validUntil(slot.workDate()));
            created.setPaymentDeadline(null);
        } else {
            created.setValidUntil(null);
            created.setPaymentDeadline(registrationLifecycle.paymentDeadline(regTime));
        }
        created.setRescheduleCount(0);
        created.setOperatorId(user.getId());
        try {
            registrationMapper.insert(created);
        } catch (DuplicateKeyException concurrentDuplicate) {
            throw new BizException(ErrorCode.BIZ_ERROR,
                    "该就诊正在安排复诊或已经安排过，请刷新后查看已有复诊挂号");
        }
        chargeService.createRegistrationCharge(created);

        Patient patient = patientMapper.selectById(original.getPatientId());
        Employee doctor = employeeMapper.selectById(original.getDoctorId());
        if (patient != null) {
            String paymentNotice = created.getValidUntil() == null
                    ? "。请在 " + registrationLifecycle.paymentTimeoutMinutes()
                            + " 分钟内完成缴费，超时自动取消" : "。挂号已生效";
            String notice = "医生已为您安排复诊：" + (doctor == null ? "" : doctor.getName() + "，")
                    + slot.workDate() + " " + slot.timeSlot()
                    + (reason == null ? "" : "；复诊原因：" + reason)
                    + paymentNotice + "。原挂号 " + original.getRegNo();
            try {
                experienceService.publish(patient.getUserId(), patient.getId(), "FOLLOW_UP",
                        "医生已安排复诊", notice, "/patient/appointments", created.getId());
            } catch (RuntimeException ignored) {
                // 消息失败不影响挂号及号源事务。
            }
        }
        auditLogService.record("CLINIC", "ARRANGE_FOLLOW_UP", "REGISTRATION",
                created.getId(), created.getRegNo(), user.getId(),
                "医生安排复诊；原挂号ID：" + original.getId() + "；新挂号ID：" + created.getId(),
                "原挂号：" + original.getRegNo(),
                "新挂号：" + created.getRegNo() + "；" + slot.workDate() + " " + slot.timeSlot()
                        + "；来源：医生复诊安排；原因：" + (reason == null ? "未填写" : reason));
        return toResult(created, original, false);
    }

    private FollowUpResultVO toResult(Registration reg, Registration original, boolean alreadyExisted) {
        Schedule schedule = scheduleMapper.selectById(reg.getScheduleId());
        Employee doctor = employeeMapper.selectById(reg.getDoctorId());
        Department dept = departmentMapper.selectById(reg.getDeptId());
        return new FollowUpResultVO(reg.getId(), reg.getRegNo(), original.getId(),
                schedule == null ? null : schedule.getWorkDate(),
                schedule == null ? null : schedule.getTimeSlot(),
                doctor == null ? null : doctor.getName(),
                dept == null ? null : dept.getDeptName(),
                reg.getFollowUpReason(), reg.getRegTime(), alreadyExisted);
    }

    private Registration existingFollowUp(Long originalRegId) {
        return registrationMapper.selectOne(Wrappers.<Registration>lambdaQuery()
                .eq(Registration::getFollowUpOfRegId, originalRegId)
                .in(Registration::getVisitStatus, 1, 2, 3, 4, 8)
                .eq(Registration::getActiveFlag, 1)
                .orderByDesc(Registration::getId).last("LIMIT 1"));
    }

    private void requireArrangeableOriginal(Registration original) {
        Integer status = original.getVisitStatus();
        if (!(Integer.valueOf(2).equals(status) || Integer.valueOf(3).equals(status)
                || Integer.valueOf(8).equals(status) || Integer.valueOf(4).equals(status))) {
            throw new BizException(ErrorCode.BIZ_ERROR,
                    "只有接诊中或已完成的原挂号可以安排复诊，待接诊、已退号或已退费挂号不可安排");
        }
    }

    private Registration requireRegistration(Long regId) {
        Registration registration = regId == null ? null : registrationMapper.selectById(regId);
        if (registration == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "原挂号不存在");
        }
        return registration;
    }

    private Registration requireRegistrationForUpdate(Long regId) {
        Registration registration = regId == null ? null : registrationMapper.selectByIdForUpdate(regId);
        if (registration == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "原挂号不存在");
        }
        return registration;
    }

    private boolean isExpired(Schedule schedule, LocalDateTime now) {
        if (schedule.getWorkDate() == null || schedule.getWorkDate().isBefore(now.toLocalDate())) {
            return true;
        }
        if (schedule.getWorkDate().isAfter(now.toLocalDate())) {
            return false;
        }
        String slot = schedule.getTimeSlot();
        if (!StringUtils.hasText(slot)) {
            return false;
        }
        String end = slot.contains("-") ? slot.substring(slot.indexOf('-') + 1) : slot;
        try {
            return !LocalTime.parse(end.trim()).isAfter(now.toLocalTime());
        } catch (RuntimeException ignored) {
            return false;
        }
    }
}
