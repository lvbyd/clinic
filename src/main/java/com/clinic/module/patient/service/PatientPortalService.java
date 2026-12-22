package com.clinic.module.patient.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.audit.service.AuditLogService;
import com.clinic.module.basic.entity.Department;
import com.clinic.module.basic.entity.Employee;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.DepartmentMapper;
import com.clinic.module.basic.mapper.EmployeeMapper;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.charge.dto.CollectDTO;
import com.clinic.module.charge.dto.CreateRefundRequestDTO;
import com.clinic.module.charge.dto.RefundRequestBriefVO;
import com.clinic.module.charge.entity.Charge;
import com.clinic.module.charge.dto.RegistrationChargeVO;
import com.clinic.module.charge.dto.UnifiedPendingChargeVO;
import com.clinic.module.charge.entity.RefundRequest;
import com.clinic.module.charge.mapper.ChargeMapper;
import com.clinic.module.charge.mapper.RefundRequestMapper;
import com.clinic.module.charge.service.ChargeService;
import com.clinic.module.charge.service.PendingChargeQueryService;
import com.clinic.module.charge.service.RefundRequestService;
import com.clinic.module.clinic.entity.Prescription;
import com.clinic.module.clinic.entity.PrescriptionItem;
import com.clinic.module.clinic.mapper.PrescriptionItemMapper;
import com.clinic.module.clinic.mapper.PrescriptionMapper;
import com.clinic.module.clinic.support.VisitStatuses;
import com.clinic.module.patient.dto.BindExistingProfileDTO;
import com.clinic.module.patient.dto.ChangePasswordDTO;
import com.clinic.module.patient.dto.PatientChargeVO;
import com.clinic.module.patient.dto.PatientPrescriptionVO;
import com.clinic.module.patient.dto.PatientProfileDTO;
import com.clinic.module.patient.dto.PatientProfileVO;
import com.clinic.module.patient.dto.PatientRegistrationVO;
import com.clinic.module.patient.dto.PortalPayDTO;
import com.clinic.module.patient.dto.PortalPrescriptionItemVO;
import com.clinic.module.patient.dto.PortalSummaryVO;
import com.clinic.module.registration.dto.DeptOptionVO;
import com.clinic.module.registration.dto.RegistrationDTO;
import com.clinic.module.registration.dto.RegistrationVO;
import com.clinic.module.registration.entity.Registration;
import com.clinic.module.registration.mapper.RegistrationMapper;
import com.clinic.module.registration.service.RegistrationLifecycleService;
import com.clinic.module.registration.service.RegistrationService;
import com.clinic.module.schedule.dto.DoctorScheduleVO;
import com.clinic.module.schedule.entity.Schedule;
import com.clinic.module.schedule.mapper.ScheduleMapper;
import com.clinic.module.schedule.service.ScheduleService;
import com.clinic.module.system.entity.SysUser;
import com.clinic.module.exam.entity.ExamOrder;
import com.clinic.module.exam.mapper.ExamOrderMapper;
import com.clinic.module.system.mapper.SysUserMapper;
import com.clinic.security.LoginUser;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PatientPortalService {

    private final PatientMapper patientMapper;
    private final RegistrationMapper registrationMapper;
    private final PrescriptionMapper presMapper;
    private final PrescriptionItemMapper itemMapper;
    private final ChargeMapper chargeMapper;
    private final RefundRequestMapper refundRequestMapper;
    private final DepartmentMapper departmentMapper;
    private final EmployeeMapper employeeMapper;
    private final ScheduleMapper scheduleMapper;
    private final ScheduleService scheduleService;
    private final RegistrationService registrationService;
    private final ChargeService chargeService;
    private final PendingChargeQueryService pendingChargeQueryService;
    private final RefundRequestService refundRequestService;
    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;
    private final ExamOrderMapper examOrderMapper;
    private final PatientExperienceService experienceService;
    private final RegistrationLifecycleService registrationLifecycle;

    public PatientPortalService(PatientMapper patientMapper, RegistrationMapper registrationMapper,
                                PrescriptionMapper presMapper, PrescriptionItemMapper itemMapper,
                                ChargeMapper chargeMapper, RefundRequestMapper refundRequestMapper,
                                DepartmentMapper departmentMapper,
                                EmployeeMapper employeeMapper, ScheduleMapper scheduleMapper,
                                ScheduleService scheduleService, RegistrationService registrationService,
                                ChargeService chargeService,
                                PendingChargeQueryService pendingChargeQueryService,
                                RefundRequestService refundRequestService,
                                SysUserMapper userMapper,
                                PasswordEncoder passwordEncoder, AuditLogService auditLogService,
                                ExamOrderMapper examOrderMapper,
                                PatientExperienceService experienceService,
                                RegistrationLifecycleService registrationLifecycle) {
        this.patientMapper = patientMapper;
        this.registrationMapper = registrationMapper;
        this.presMapper = presMapper;
        this.itemMapper = itemMapper;
        this.chargeMapper = chargeMapper;
        this.refundRequestMapper = refundRequestMapper;
        this.departmentMapper = departmentMapper;
        this.employeeMapper = employeeMapper;
        this.scheduleMapper = scheduleMapper;
        this.scheduleService = scheduleService;
        this.registrationService = registrationService;
        this.chargeService = chargeService;
        this.pendingChargeQueryService = pendingChargeQueryService;
        this.refundRequestService = refundRequestService;
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.auditLogService = auditLogService;
        this.examOrderMapper = examOrderMapper;
        this.experienceService = experienceService;
        this.registrationLifecycle = registrationLifecycle;
    }

    public PatientProfileVO profile(LoginUser user) {
        Patient patient = currentPatient(user);
        return new PatientProfileVO(patient.getId(), patient.getName(), patient.getGender(),
                patient.getBirthday(), patient.getIdCard(), patient.getPhone(), patient.getAddress(),
                patient.getAllergyHistory(), user.getUsername());
    }

    @Transactional
    public void updateProfile(PatientProfileDTO dto, LoginUser user) {
        Patient patient = currentPatient(user);
        if (StringUtils.hasText(dto.phone())) {
            patient.setPhone(dto.phone());
        }
        patient.setAddress(dto.address());
        patient.setAllergyHistory(dto.allergyHistory());
        patientMapper.updateById(patient);
    }

    @Transactional
    public void changePassword(ChangePasswordDTO dto, LoginUser user) {
        currentPatient(user);
        SysUser account = userMapper.selectById(user.getId());
        if (account == null || !passwordEncoder.matches(dto.oldPassword(), account.getPassword())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "当前密码不正确");
        }
        if (passwordEncoder.matches(dto.newPassword(), account.getPassword())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "新密码不能与当前密码相同");
        }
        account.setPassword(passwordEncoder.encode(dto.newPassword()));
        userMapper.updateById(account);
        auditLogService.record("PATIENT", "PASSWORD_CHANGE", "SYS_USER", account.getId(),
                account.getUsername(), user.getId(), "患者修改登录密码",
                "密码已设置", "密码已修改");
    }

    @Transactional
    public void bindExistingProfile(BindExistingProfileDTO dto, LoginUser user) {
        Patient current = currentPatient(user);
        SysUser account = userMapper.selectById(user.getId());
        if (account == null || !passwordEncoder.matches(dto.currentPassword(), account.getPassword())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "当前登录密码不正确");
        }
        long history = registrationMapper.selectCount(Wrappers.<Registration>lambdaQuery()
                        .eq(Registration::getPatientId, current.getId()))
                + presMapper.selectCount(Wrappers.<Prescription>lambdaQuery()
                .eq(Prescription::getPatientId, current.getId()))
                + chargeMapper.selectCount(Wrappers.<Charge>lambdaQuery()
                .eq(Charge::getPatientId, current.getId()));
        if (history > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR,
                    "当前空档案已有挂号、处方或收费记录，请到前台办理档案合并");
        }

        Patient target = patientMapper.selectOne(Wrappers.<Patient>lambdaQuery()
                .eq(Patient::getIdCard, dto.idCard().toUpperCase()).last("LIMIT 1"));
        boolean matched = target != null && !target.getId().equals(current.getId())
                && target.getUserId() == null
                && dto.realName().trim().equals(target.getName())
                && dto.phone().equals(target.getPhone());
        if (!matched) {
            throw new BizException(ErrorCode.BIZ_ERROR, "未找到信息一致且尚未绑定账号的门诊档案");
        }

        patientMapper.update(null, Wrappers.<Patient>lambdaUpdate()
                .eq(Patient::getId, current.getId())
                .eq(Patient::getUserId, user.getId())
                .set(Patient::getUserId, null));
        int bound = patientMapper.update(null, Wrappers.<Patient>lambdaUpdate()
                .eq(Patient::getId, target.getId())
                .isNull(Patient::getUserId)
                .set(Patient::getUserId, user.getId()));
        if (bound == 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该门诊档案已被其他账号绑定，请刷新后重试");
        }
        auditLogService.record("PATIENT", "PROFILE_REBIND", "PATIENT", target.getId(),
                target.getIdCard(), user.getId(), "患者账号改绑已有门诊档案",
                "原空档案ID：" + current.getId(), "新档案ID：" + target.getId());
    }

    public PortalSummaryVO summary(LoginUser user) {
        registrationLifecycle.touch();
        Patient patient = currentPatient(user);
        long waiting = registrationMapper.selectCount(Wrappers.<Registration>lambdaQuery()
                .eq(Registration::getPatientId, patient.getId())
                .in(Registration::getVisitStatus, 1, 2));
        long completed = registrationMapper.selectCount(Wrappers.<Registration>lambdaQuery()
                .eq(Registration::getPatientId, patient.getId())
                .eq(Registration::getVisitStatus, 4));
        List<Prescription> pending = presMapper.selectList(Wrappers.<Prescription>lambdaQuery()
                .eq(Prescription::getPatientId, patient.getId())
                .eq(Prescription::getStatus, 1));
        long readyPickup = presMapper.selectCount(Wrappers.<Prescription>lambdaQuery()
                .eq(Prescription::getPatientId, patient.getId())
                .eq(Prescription::getStatus, 2));
        BigDecimal amount = BigDecimal.ZERO;
        if (!pending.isEmpty()) {
            Map<Long, Registration> regs = registrationsOf(pending);
            Map<Long, BigDecimal> registrationFees = registrationFeeAllocations(pending, regs);
            for (Prescription pres : pending) {
                amount = amount.add(pres.getTotalAmount() == null ? BigDecimal.ZERO : pres.getTotalAmount())
                        .add(registrationFees.getOrDefault(pres.getId(), BigDecimal.ZERO));
            }
        }
        List<ExamOrder> pendingExams = examOrderMapper.selectList(Wrappers.<ExamOrder>lambdaQuery()
                .eq(ExamOrder::getPatientId, patient.getId()).eq(ExamOrder::getStatus, 1));
        List<RegistrationChargeVO> pendingRegistrations =
                chargeService.pendingRegistrationCharges(null, patient.getId());
        amount = amount.add(pendingExams.stream().map(ExamOrder::getTotalAmount)
                .filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add));
        amount = amount.add(pendingRegistrations.stream().map(RegistrationChargeVO::totalAmount)
                .filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add));
        return new PortalSummaryVO(waiting,
                pending.size() + pendingExams.size() + pendingRegistrations.size(), amount, completed,
                readyPickup, nextRegistrationOf(patient));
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

    public List<DoctorScheduleVO> schedules(Long deptId, LocalDate date) {
        return scheduleService.available(deptId, date == null ? LocalDate.now() : date);
    }

    @Transactional
    public RegistrationVO createRegistration(Long scheduleId, LoginUser user) {
        Patient patient = currentPatient(user);
        RegistrationVO result = registrationService.create(
                new RegistrationDTO(patient.getId(), scheduleId, 2), user.getId());
        try {
            String deadlineNotice = result.validUntil() == null
                    ? "；请在 " + result.paymentDeadline().toLocalTime().toString().substring(0, 5)
                            + " 前完成缴费，超时号源自动取消"
                    : "；挂号已生效";
            experienceService.publish(user.getId(), patient.getId(), "REG_SUCCESS", "挂号成功",
                    "已为 " + patient.getName() + " 挂号：" + result.deptName() + " · "
                            + result.doctorName() + "，" + result.workDate() + " " + result.timeSlot()
                            + deadlineNotice,
                    "/patient/appointments", result.id());
        } catch (RuntimeException ignored) {
            // 消息写入失败不回滚挂号主流程
        }
        return result;
    }

    public IPage<PatientRegistrationVO> registrations(long page, long size, Integer visitStatus,
                                                      LoginUser user) {
        registrationLifecycle.touch();
        Patient patient = currentPatient(user);
        var wrapper = Wrappers.<Registration>lambdaQuery()
                .eq(Registration::getPatientId, patient.getId());
        if (visitStatus != null) {
            wrapper.eq(Registration::getVisitStatus, visitStatus);
        }
        wrapper.orderByDesc(Registration::getId);

        IPage<Registration> result = registrationMapper.selectPage(new Page<>(page, size), wrapper);
        List<Registration> records = result.getRecords();
        if (records.isEmpty()) {
            return result.convert(r -> toRegistrationVO(r, null, null, null));
        }
        Map<Long, Employee> doctors = employeeMapper.selectBatchIds(
                        records.stream().map(Registration::getDoctorId).distinct().toList())
                .stream().collect(Collectors.toMap(Employee::getId, Function.identity()));
        Map<Long, Department> depts = departmentMapper.selectBatchIds(
                        records.stream().map(Registration::getDeptId).distinct().toList())
                .stream().collect(Collectors.toMap(Department::getId, Function.identity()));
        Map<Long, Schedule> schedules = scheduleMapper.selectBatchIds(
                        records.stream().map(Registration::getScheduleId).distinct().toList())
                .stream().collect(Collectors.toMap(Schedule::getId, Function.identity()));
        return result.convert(r -> toRegistrationVO(r, doctors.get(r.getDoctorId()),
                depts.get(r.getDeptId()), schedules.get(r.getScheduleId())));
    }

    @Transactional
    public void cancel(Long regId, String reason, LoginUser user) {
        registrationLifecycle.expirePaymentDue();
        registrationLifecycle.expireDue();
        Patient patient = currentPatient(user);
        Registration reg = registrationMapper.selectById(regId);
        if (reg == null || !patient.getId().equals(reg.getPatientId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "该挂号不属于当前账号");
        }
        if (reg.getVisitStatus() != 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "只有待接诊的挂号可以退号");
        }
        registrationService.cancel(regId,
                StringUtils.hasText(reason) ? reason : "患者自助退号", user.getId());
    }

    @Transactional
    public PatientRegistrationVO reschedule(Long regId, Long scheduleId, LoginUser user) {
        Patient patient = currentPatient(user);
        Registration updated = registrationService.reschedule(
                regId, patient.getId(), scheduleId, user.getId());
        Schedule schedule = scheduleMapper.selectById(updated.getScheduleId());
        Employee doctor = employeeMapper.selectById(updated.getDoctorId());
        Department dept = departmentMapper.selectById(updated.getDeptId());
        String validDate = updated.getValidUntil().getMonthValue() + " 月 "
                + updated.getValidUntil().getDayOfMonth() + " 日";
        String content = "挂号已改至 " + schedule.getWorkDate() + " " + schedule.getTimeSlot()
                + "，科室：" + (dept == null ? "原科室" : dept.getDeptName())
                + "，医生：" + (doctor == null ? "原医生" : doctor.getName())
                + "；有效期至 " + validDate + "。";
        experienceService.publishReschedule(user.getId(), patient.getId(), updated.getId(),
                updated.getRescheduleCount() == null ? 0 : updated.getRescheduleCount(), content);
        return toRegistrationVO(updated, doctor, dept, schedule);
    }

    public IPage<PatientPrescriptionVO> prescriptions(long page, long size, Integer status,
                                                      LoginUser user) {
        Patient patient = currentPatient(user);
        var wrapper = Wrappers.<Prescription>lambdaQuery()
                .eq(Prescription::getPatientId, patient.getId());
        if (status != null) {
            wrapper.eq(Prescription::getStatus, status);
        }
        wrapper.orderByDesc(Prescription::getId);

        IPage<Prescription> result = presMapper.selectPage(new Page<>(page, size), wrapper);
        Map<Long, PatientPrescriptionVO> mapped = toPrescriptionVOs(result.getRecords()).stream()
                .collect(Collectors.toMap(PatientPrescriptionVO::presId, Function.identity()));
        return result.convert(p -> mapped.get(p.getId()));
    }

    public IPage<UnifiedPendingChargeVO> pendingUnified(LoginUser user, long page, long size, String sort) {
        Patient patient = currentPatient(user);
        return pendingChargeQueryService.pendingUnified(page, size, null, null, sort, patient.getId());
    }

    public List<PatientPrescriptionVO> pendingCharges(LoginUser user) {
        return pendingCharges(user, "desc");
    }

    public List<PatientPrescriptionVO> pendingCharges(LoginUser user, String sort) {
        Patient patient = currentPatient(user);
        boolean asc = PendingChargeQueryService.ascending(sort);
        var wrapper = Wrappers.<Prescription>lambdaQuery()
                .eq(Prescription::getPatientId, patient.getId())
                .eq(Prescription::getStatus, 1);
        if (asc) {
            wrapper.orderByAsc(Prescription::getCreateTime);
        } else {
            wrapper.orderByDesc(Prescription::getCreateTime);
        }
        wrapper.orderByDesc(Prescription::getPresNo);
        List<Prescription> list = presMapper.selectList(wrapper);
        return toPrescriptionVOs(list);
    }

    public List<RegistrationChargeVO> pendingRegistrationCharges(LoginUser user) {
        Patient patient = currentPatient(user);
        return chargeService.pendingRegistrationCharges(null, patient.getId());
    }

    public Long payRegistrationCharge(Long chargeId, Integer payType, LoginUser user) {
        Patient patient = currentPatient(user);
        Charge charge = chargeMapper.selectById(chargeId);
        if (charge == null || !patient.getId().equals(charge.getPatientId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "挂号费收费单不存在或不属于当前就诊人");
        }
        return chargeService.collectRegistration(chargeId, payType, user, 2);
    }

    @Transactional
    public Long pay(PortalPayDTO dto, LoginUser user) {
        Patient patient = currentPatient(user);
        Prescription pres = presMapper.selectById(dto.presId());
        if (pres == null || !patient.getId().equals(pres.getPatientId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "处方不存在或不属于当前账号");
        }
        return chargeService.collectSelf(new CollectDTO(dto.presId(), dto.payType()), user);
    }

    @Transactional
    public Long createRefundRequest(CreateRefundRequestDTO dto, LoginUser user) {
        Patient patient = currentPatient(user);
        return refundRequestService.create(dto, patient.getId(), user);
    }

    public IPage<PatientChargeVO> charges(long page, long size, LoginUser user) {
        return charges(page, size, user, "desc");
    }

    public IPage<PatientChargeVO> charges(long page, long size, LoginUser user, String sort) {
        Patient patient = currentPatient(user);
        boolean asc = PendingChargeQueryService.ascending(sort);
        IPage<Charge> result = chargeMapper.selectPage(new Page<>(page, size),
                Wrappers.<Charge>lambdaQuery()
                        .eq(Charge::getPatientId, patient.getId())
                        .last("ORDER BY COALESCE(pay_time, create_time) " + (asc ? "ASC" : "DESC")
                                + ", charge_no DESC, id DESC"));
        List<Charge> records = result.getRecords();
        if (records.isEmpty()) {
            return result.convert(c -> new PatientChargeVO(c.getId(), c.getChargeNo(),
                    c.getAmount(), c.getPayType(), c.getChannel(), c.getPayStatus(), null,
                    c.getPayTime(), c.getRefundTime(), c.getRefundReason(), null));
        }
        List<Long> presIds = records.stream().map(Charge::getPresId)
                .filter(java.util.Objects::nonNull).distinct().toList();
        Map<Long, Prescription> prescriptions = presIds.isEmpty() ? Collections.emptyMap()
                : presMapper.selectBatchIds(presIds).stream()
                .collect(Collectors.toMap(Prescription::getId, Function.identity()));
        List<RefundRequest> requests = refundRequestMapper.selectList(
                Wrappers.<RefundRequest>lambdaQuery()
                        .in(RefundRequest::getChargeId,
                                records.stream().map(Charge::getId).toList())
                        .orderByDesc(RefundRequest::getId));
        Map<Long, RefundRequest> latestRequest = new LinkedHashMap<>();
        for (RefundRequest request : requests) {
            latestRequest.putIfAbsent(request.getChargeId(), request);
        }
        return result.convert(c -> {
            Prescription pres = prescriptions.get(c.getPresId());
            RefundRequest r = latestRequest.get(c.getId());
            RefundRequestBriefVO brief = r == null ? null : new RefundRequestBriefVO(
                    r.getId(), r.getStatus(), r.getReason(), r.getReviewRemark(),
                    r.getApplyTime(), r.getReviewTime(), r.getReviewerName());
            return new PatientChargeVO(c.getId(), c.getChargeNo(), c.getAmount(),
                    c.getPayType(), c.getChannel(), c.getPayStatus(),
                    pres == null ? null : pres.getStatus(), c.getPayTime(),
                    c.getRefundTime(), c.getRefundReason(), brief);
        });
    }

    private Patient currentPatient(LoginUser user) {
        if (user == null || !"patient".equals(user.getRoleCode())) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅患者账号可访问");
        }
        Long selectedId = com.clinic.module.patient.support.PatientContext.get();
        Patient patient = selectedId == null
                ? patientMapper.selectOne(Wrappers.<Patient>lambdaQuery()
                    .eq(Patient::getUserId, user.getId()).last("LIMIT 1"))
                : patientMapper.selectById(selectedId);
        if (patient == null) {
            throw new BizException(ErrorCode.FORBIDDEN, "当前账号未关联患者档案");
        }
        return patient;
    }

    private Map<Long, Registration> registrationsOf(List<Prescription> list) {
        List<Long> ids = list.stream().map(Prescription::getRegId).distinct().toList();
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        return registrationMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(Registration::getId, Function.identity()));
    }

    private PortalSummaryVO.NextRegistration nextRegistrationOf(Patient patient) {
        List<Registration> candidates = registrationMapper.selectList(
                Wrappers.<Registration>lambdaQuery()
                        .eq(Registration::getPatientId, patient.getId())
                        .in(Registration::getVisitStatus, 1, 2));
        if (candidates.isEmpty()) {
            return null;
        }
        Map<Long, Schedule> schedules = scheduleMapper.selectBatchIds(
                        candidates.stream().map(Registration::getScheduleId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(Schedule::getId, Function.identity()));
        LocalDate today = LocalDate.now();
        Registration next = candidates.stream()
                .filter(reg -> {
                    Schedule schedule = schedules.get(reg.getScheduleId());
                    return schedule != null && schedule.getWorkDate() != null
                            && !schedule.getWorkDate().isBefore(today);
                })
                .min((left, right) -> {
                    Schedule leftSchedule = schedules.get(left.getScheduleId());
                    Schedule rightSchedule = schedules.get(right.getScheduleId());
                    int date = leftSchedule.getWorkDate().compareTo(rightSchedule.getWorkDate());
                    if (date != 0) {
                        return date;
                    }
                    int slot = StringUtils.hasText(leftSchedule.getTimeSlot())
                            && StringUtils.hasText(rightSchedule.getTimeSlot())
                            ? leftSchedule.getTimeSlot().compareTo(rightSchedule.getTimeSlot()) : 0;
                    return slot != 0 ? slot : left.getId().compareTo(right.getId());
                })
                .orElse(null);
        if (next == null) {
            return null;
        }
        Schedule schedule = schedules.get(next.getScheduleId());
        Department dept = next.getDeptId() == null ? null
                : departmentMapper.selectById(next.getDeptId());
        Employee doctor = next.getDoctorId() == null ? null
                : employeeMapper.selectById(next.getDoctorId());
        return new PortalSummaryVO.NextRegistration(next.getId(),
                dept == null ? null : dept.getDeptName(),
                doctor == null ? null : doctor.getName(),
                schedule.getWorkDate(), schedule.getTimeSlot(), next.getVisitStatus());
    }

    /**
     * 兼容没有独立挂号费收费单的历史数据：同一挂号的挂号费只分摊到最早一张待缴费处方，
     * 追加处方不会重复放大待缴金额。新建挂号已有独立收费单，因此不在这里分摊。
     */
    private Map<Long, BigDecimal> registrationFeeAllocations(List<Prescription> prescriptions,
                                                              Map<Long, Registration> regs) {
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        Map<Long, Prescription> firstPendingByReg = new LinkedHashMap<>();
        prescriptions.stream()
                .filter(pres -> Integer.valueOf(1).equals(pres.getStatus()))
                .sorted(java.util.Comparator.comparing(Prescription::getId))
                .forEach(pres -> firstPendingByReg.putIfAbsent(pres.getRegId(), pres));
        firstPendingByReg.values().forEach(pres -> {
            Registration reg = regs.get(pres.getRegId());
            if (reg != null && reg.getRegFee() != null && reg.getRegFee().signum() > 0
                    && !chargeService.hasSeparatedRegistrationCharge(reg.getId())) {
                result.put(pres.getId(), reg.getRegFee());
            }
        });
        return result;
    }

    private List<PatientPrescriptionVO> toPrescriptionVOs(List<Prescription> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        List<Long> presIds = list.stream().map(Prescription::getId).toList();
        Map<Long, List<PrescriptionItem>> items = itemMapper.selectList(
                        Wrappers.<PrescriptionItem>lambdaQuery().in(PrescriptionItem::getPresId, presIds))
                .stream().collect(Collectors.groupingBy(PrescriptionItem::getPresId,
                        LinkedHashMap::new, Collectors.toList()));
        Map<Long, Registration> regs = registrationsOf(list);
        List<Registration> regList = regs.values().stream().toList();
        List<Long> doctorIds = regList.stream().map(Registration::getDoctorId)
                .distinct().toList();
        List<Long> deptIds = regList.stream().map(Registration::getDeptId)
                .distinct().toList();
        Map<Long, Employee> doctors = doctorIds.isEmpty() ? Collections.emptyMap()
                : employeeMapper.selectBatchIds(doctorIds).stream()
                .collect(Collectors.toMap(Employee::getId, Function.identity()));
        Map<Long, Department> depts = deptIds.isEmpty() ? Collections.emptyMap()
                : departmentMapper.selectBatchIds(deptIds).stream()
                .collect(Collectors.toMap(Department::getId, Function.identity()));
        Map<Long, BigDecimal> registrationFees = registrationFeeAllocations(list, regs);
        List<PatientPrescriptionVO> result = new ArrayList<>();
        for (Prescription pres : list) {
            Registration reg = regs.get(pres.getRegId());
            Employee doctor = reg == null ? null : doctors.get(reg.getDoctorId());
            Department dept = reg == null ? null : depts.get(reg.getDeptId());
            BigDecimal presAmount = pres.getTotalAmount() == null
                    ? BigDecimal.ZERO : pres.getTotalAmount();
            BigDecimal regFee = registrationFees.getOrDefault(pres.getId(), BigDecimal.ZERO);
            List<PortalPrescriptionItemVO> itemVOs = items.getOrDefault(pres.getId(), List.of())
                    .stream()
                    .map(i -> new PortalPrescriptionItemVO(i.getMedicineName(), i.getSpec(),
                            i.getQuantity(), i.getUnitPrice(), i.getDosage(), i.getFrequency(),
                            i.getDays(), i.getSubtotal()))
                    .toList();
            result.add(new PatientPrescriptionVO(pres.getId(), pres.getPresNo(), pres.getRegId(),
                    doctor == null ? null : doctor.getName(),
                    dept == null ? null : dept.getDeptName(),
                    pres.getDiagnosis(), pres.getAdvice(), regFee, presAmount,
                    regFee.add(presAmount), pres.getStatus(), pres.getCreateTime(), itemVOs));
        }
        return result;
    }

    private PatientRegistrationVO toRegistrationVO(Registration reg, Employee doctor,
                                                   Department dept, Schedule schedule) {
        LocalDate today = LocalDate.now();
        LocalDateTime now = LocalDateTime.now();
        LocalDate workDate = schedule == null ? null : schedule.getWorkDate();
        LocalDateTime validUntil = reg.getValidUntil();
        LocalDateTime paymentDeadline = reg.getPaymentDeadline();
        boolean checkedIn = reg.getCheckinTime() != null;
        Integer status = VisitStatuses.canonical(reg.getVisitStatus());
        boolean expired = Integer.valueOf(VisitStatuses.EXPIRED).equals(status);
        boolean paymentPending = Integer.valueOf(VisitStatuses.WAITING).equals(status)
                && validUntil == null && paymentDeadline != null && paymentDeadline.isAfter(now);
        boolean noShow = Integer.valueOf(VisitStatuses.WAITING).equals(status)
                && workDate != null && workDate.isBefore(today) && !checkedIn
                && validUntil != null && validUntil.isAfter(now);
        int reschedules = reg.getRescheduleCount() == null ? 0 : reg.getRescheduleCount();
        return new PatientRegistrationVO(reg.getId(), reg.getRegNo(),
                dept == null ? null : dept.getDeptName(),
                doctor == null ? null : doctor.getName(),
                reg.getDeptId(),
                reg.getDoctorId(),
                workDate,
                schedule == null ? null : schedule.getTimeSlot(),
                reg.getRegFee(), status, reg.getRegTime(),
                reg.getSource(), reg.getFollowUpOfRegId(), reg.getFollowUpReason(),
                reg.getCompletedTime(), validUntil, reschedules,
                RegistrationLifecycleService.remainingDays(validUntil, today),
                checkedIn, chargeService.isRegistrationFeePaid(reg.getId(), reg.getRegFee()),
                expired, noShow, noShow && reschedules < 2, paymentDeadline, paymentPending);
    }
}
