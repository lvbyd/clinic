package com.clinic.module.charge.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.audit.service.AuditLogService;
import com.clinic.module.charge.dto.ChargeVO;
import com.clinic.module.charge.dto.CollectDTO;
import com.clinic.module.charge.dto.PendingChargeVO;
import com.clinic.module.charge.dto.RegistrationChargeVO;
import com.clinic.module.charge.entity.Charge;
import com.clinic.module.charge.entity.RefundRequest;
import com.clinic.module.charge.mapper.ChargeMapper;
import com.clinic.module.charge.mapper.RefundRequestMapper;
import com.clinic.module.clinic.entity.Prescription;
import com.clinic.module.clinic.mapper.PrescriptionMapper;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.registration.entity.Registration;
import com.clinic.module.registration.mapper.RegistrationMapper;
import com.clinic.module.registration.service.RegistrationLifecycleService;
import com.clinic.module.schedule.entity.Schedule;
import com.clinic.module.schedule.mapper.ScheduleMapper;
import com.clinic.module.pharmacy.dto.DrugReturnResultVO;
import com.clinic.module.pharmacy.service.PharmacyService;
import com.clinic.module.exam.entity.ExamOrder;
import com.clinic.module.exam.mapper.ExamOrderMapper;
import com.clinic.module.payment.service.PaymentService;
import com.clinic.module.patient.service.PatientExperienceService;
import com.clinic.module.system.entity.SysUser;
import com.clinic.module.system.mapper.SysUserMapper;
import com.clinic.security.LoginUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ChargeService {

    private static final DateTimeFormatter NO_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final ChargeMapper chargeMapper;
    private final PrescriptionMapper presMapper;
    private final PatientMapper patientMapper;
    private final RegistrationMapper registrationMapper;
    private final SysUserMapper userMapper;
    private final RefundRequestMapper refundRequestMapper;
    private final PharmacyService pharmacyService;
    private final AuditLogService auditLogService;
    private final PaymentService paymentService;
    private final PatientExperienceService experienceService;
    private final ExamOrderMapper examOrderMapper;
    private final RegistrationLifecycleService registrationLifecycle;
    private final TransactionTemplate transactionTemplate;
    private final ScheduleMapper scheduleMapper;

    public ChargeService(ChargeMapper chargeMapper, PrescriptionMapper presMapper,
                         PatientMapper patientMapper, RegistrationMapper registrationMapper,
                         SysUserMapper userMapper, RefundRequestMapper refundRequestMapper,
                         PharmacyService pharmacyService,
                                 AuditLogService auditLogService, PaymentService paymentService,
                                 PatientExperienceService experienceService,
                                 ExamOrderMapper examOrderMapper,
                                 RegistrationLifecycleService registrationLifecycle,
                                 PlatformTransactionManager transactionManager,
                                 ScheduleMapper scheduleMapper) {
        this.chargeMapper = chargeMapper;
        this.presMapper = presMapper;
        this.patientMapper = patientMapper;
        this.registrationMapper = registrationMapper;
        this.userMapper = userMapper;
        this.refundRequestMapper = refundRequestMapper;
        this.pharmacyService = pharmacyService;
        this.auditLogService = auditLogService;
        this.paymentService = paymentService;
        this.experienceService = experienceService;
        this.examOrderMapper = examOrderMapper;
        this.registrationLifecycle = registrationLifecycle;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.scheduleMapper = scheduleMapper;
    }

    public IPage<PendingChargeVO> pending(long page, long size, String keyword) {
        var wrapper = Wrappers.<Prescription>lambdaQuery().eq(Prescription::getStatus, 1);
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
        wrapper.orderByAsc(Prescription::getId);

        IPage<Prescription> result = presMapper.selectPage(new Page<>(page, size), wrapper);
        List<Prescription> records = result.getRecords();
        if (records.isEmpty()) {
            return result.convert(p -> toPendingVO(p, null, null));
        }
        Map<Long, Patient> patients = patientMapper.selectBatchIds(
                        records.stream().map(Prescription::getPatientId).distinct().toList())
                .stream().collect(Collectors.toMap(Patient::getId, Function.identity()));
        Map<Long, Registration> regs = registrationMapper.selectBatchIds(
                        records.stream().map(Prescription::getRegId).distinct().toList())
                .stream().collect(Collectors.toMap(Registration::getId, Function.identity()));
        return result.convert(p -> toPendingVO(p, patients.get(p.getPatientId()),
                regs.get(p.getRegId())));
    }

    @Transactional
    public Long createRegistrationCharge(Registration reg) {
        if (reg == null || reg.getId() == null || reg.getRegFee() == null
                || reg.getRegFee().signum() <= 0) {
            return null;
        }
        List<Charge> existing = chargeMapper.selectList(Wrappers.<Charge>lambdaQuery()
                .eq(Charge::getRegId, reg.getId())
                .isNull(Charge::getPresId)
                .isNull(Charge::getExamOrderId)
                .gt(Charge::getRegFee, BigDecimal.ZERO));
        if (!existing.isEmpty()) {
            return existing.get(0).getId();
        }
        Charge charge = new Charge();
        charge.setChargeNo("RG" + reg.getRegNo());
        charge.setPatientId(reg.getPatientId());
        charge.setRegId(reg.getId());
        charge.setRegFee(reg.getRegFee());
        charge.setPresAmount(BigDecimal.ZERO);
        charge.setExamAmount(BigDecimal.ZERO);
        charge.setAmount(reg.getRegFee());
        charge.setPayStatus(1);
        charge.setCreateTime(LocalDateTime.now());
        chargeMapper.insert(charge);
        return charge.getId();
    }

    public List<RegistrationChargeVO> pendingRegistrationCharges(String keyword, Long patientId) {
        registrationLifecycle.expirePaymentDue();
        var wrapper = Wrappers.<Charge>lambdaQuery()
                .eq(Charge::getPayStatus, 1)
                .eq(patientId != null, Charge::getPatientId, patientId)
                .isNotNull(Charge::getRegId)
                .isNull(Charge::getPresId)
                .isNull(Charge::getExamOrderId)
                .gt(Charge::getRegFee, BigDecimal.ZERO)
                .orderByAsc(Charge::getId);
        List<Charge> charges = chargeMapper.selectList(wrapper);
        if (charges.isEmpty()) {
            return List.of();
        }
        Map<Long, Registration> registrations = registrationMapper.selectBatchIds(
                        charges.stream().map(Charge::getRegId).distinct().toList())
                .stream().collect(Collectors.toMap(Registration::getId, Function.identity()));
        Map<Long, Patient> patients = patientMapper.selectBatchIds(
                        charges.stream().map(Charge::getPatientId).distinct().toList())
                .stream().collect(Collectors.toMap(Patient::getId, Function.identity()));
        String normalized = StringUtils.hasText(keyword) ? keyword.trim().toLowerCase() : null;
        return charges.stream().map(charge -> {
            Registration reg = registrations.get(charge.getRegId());
            Patient patient = patients.get(charge.getPatientId());
            return new RegistrationChargeVO(charge.getId(), charge.getChargeNo(),
                    charge.getRegId(), reg == null ? null : reg.getRegNo(),
                    charge.getPatientId(), patient == null ? null : patient.getName(),
                    patient == null ? null : patient.getGender(),
                    patient == null ? null : patient.getPhone(),
                    charge.getRegFee(), charge.getAmount(), charge.getCreateTime(),
                    reg == null ? null : reg.getPaymentDeadline());
        }).filter(row -> normalized == null
                || contains(row.chargeNo(), normalized)
                || contains(row.regNo(), normalized)
                || contains(row.patientName(), normalized)
                || contains(row.patientPhone(), normalized)).toList();
    }

    public boolean hasSeparatedRegistrationCharge(Long regId) {
        return regId != null && chargeMapper.selectCount(Wrappers.<Charge>lambdaQuery()
                .eq(Charge::getRegId, regId)
                .isNull(Charge::getPresId)
                .isNull(Charge::getExamOrderId)
                .gt(Charge::getRegFee, BigDecimal.ZERO)
                .in(Charge::getPayStatus, 1, 2)) > 0;
    }

    public boolean isRegistrationFeePaid(Long regId, BigDecimal fee) {
        if (fee == null || fee.signum() <= 0) {
            return true;
        }
        return chargeMapper.selectCount(Wrappers.<Charge>lambdaQuery()
                .eq(Charge::getRegId, regId)
                .isNull(Charge::getPresId)
                .isNull(Charge::getExamOrderId)
                .gt(Charge::getRegFee, BigDecimal.ZERO)
                .eq(Charge::getPayStatus, 2)) > 0;
    }

    public Long collectRegistration(Long chargeId, Integer payType, LoginUser user, int channel) {
        // 先让已超时记录在独立事务中进入状态 9；即使随后缴费被拒，取消和释放也不会回滚。
        registrationLifecycle.expirePaymentDue();
        Long result = transactionTemplate.execute(status ->
                collectRegistrationInTransaction(chargeId, payType, user, channel));
        return result;
    }

    private Long collectRegistrationInTransaction(Long chargeId, Integer payType,
                                                  LoginUser user, int channel) {
        Charge charge = chargeMapper.selectById(chargeId);
        if (charge == null || !isRegistrationCharge(charge)) {
            throw new BizException(ErrorCode.NOT_FOUND, "挂号费收费单不存在");
        }
        if (charge.getPayStatus() == 2) {
            return charge.getId();
        }
        if (charge.getPayStatus() == 4) {
            throw new BizException(ErrorCode.BIZ_ERROR, "挂号缴费已超时并自动取消，请重新挂号");
        }
        if (charge.getPayStatus() != 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "挂号费收费单当前不可缴费");
        }
        Registration registration = registrationMapper.selectByIdForUpdate(charge.getRegId());
        if (registration == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "挂号记录不存在");
        }
        if (Integer.valueOf(com.clinic.module.clinic.support.VisitStatuses.PAYMENT_TIMED_OUT)
                .equals(registration.getVisitStatus())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "挂号缴费已超时并自动取消，请重新挂号");
        }
        if (!Integer.valueOf(com.clinic.module.clinic.support.VisitStatuses.WAITING)
                .equals(registration.getVisitStatus())) {
            throw new BizException(ErrorCode.BIZ_ERROR, "挂号当前状态不可缴费，请重新挂号");
        }
        LocalDateTime now = LocalDateTime.now();
        if (registration.getValidUntil() == null) {
            if (registration.getPaymentDeadline() == null
                    || !registration.getPaymentDeadline().isAfter(now)) {
                throw new BizException(ErrorCode.BIZ_ERROR, "挂号缴费已超时并自动取消，请重新挂号");
            }
            Schedule schedule = scheduleMapper.selectById(registration.getScheduleId());
            if (schedule == null || schedule.getWorkDate() == null) {
                throw new BizException(ErrorCode.BIZ_ERROR, "挂号号源不存在，无法激活有效期");
            }
            // 有效期只在支付成功事务内首次生效。
            LocalDateTime validUntil = RegistrationLifecycleService.validUntil(schedule.getWorkDate());
            int activated = registrationMapper.update(null, Wrappers.<Registration>lambdaUpdate()
                    .eq(Registration::getId, registration.getId())
                    .eq(Registration::getVisitStatus, 1)
                    .isNull(Registration::getValidUntil)
                    .gt(Registration::getPaymentDeadline, now)
                    .set(Registration::getValidUntil, validUntil));
            if (activated == 0) {
                throw new BizException(ErrorCode.BIZ_ERROR, "挂号状态或缴费时限已变化，请刷新后重试");
            }
            registration.setValidUntil(validUntil);
        }
        int updated = chargeMapper.update(null, Wrappers.<Charge>lambdaUpdate()
                .eq(Charge::getId, chargeId)
                .eq(Charge::getPayStatus, 1)
                .set(Charge::getPayStatus, 2)
                .set(Charge::getPayType, payType)
                .set(Charge::getChannel, channel)
                .set(Charge::getCashierId, user == null ? null : user.getId())
                .set(Charge::getPayTime, now));
        if (updated == 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "挂号费已缴费或状态已变化，请刷新后重试");
        }
        paymentService.record(charge.getId(), charge.getPatientId(), charge.getAmount(), payType,
                user == null ? null : user.getId(), "registration-charge:" + charge.getId());
        auditLogService.record("CHARGE", "COLLECT", "CHARGE", charge.getId(),
                charge.getChargeNo(), user == null ? null : user.getId(),
                channel == 2 ? "患者自助缴纳挂号费" : "窗口收取挂号费",
                "挂号费：待缴费；有效期未生效",
                "挂号费：已缴费；金额：" + charge.getAmount()
                        + "；有效期至：" + registration.getValidUntil());
        return charge.getId();
    }

    @Transactional
    public void cancelRegistrationCharge(Long regId, String reason, Long operatorId) {
        List<Charge> charges = chargeMapper.selectList(Wrappers.<Charge>lambdaQuery()
                .eq(Charge::getRegId, regId)
                .isNull(Charge::getPresId)
                .isNull(Charge::getExamOrderId)
                .gt(Charge::getRegFee, BigDecimal.ZERO));
        for (Charge charge : charges) {
            if (charge.getPayStatus() == 1) {
                chargeMapper.update(null, Wrappers.<Charge>lambdaUpdate()
                        .eq(Charge::getId, charge.getId())
                        .eq(Charge::getPayStatus, 1)
                        .set(Charge::getPayStatus, 4));
            } else if (charge.getPayStatus() == 2) {
                int updated = chargeMapper.update(null, Wrappers.<Charge>lambdaUpdate()
                        .eq(Charge::getId, charge.getId())
                        .eq(Charge::getPayStatus, 2)
                        .set(Charge::getPayStatus, 3)
                        .set(Charge::getRefundTime, LocalDateTime.now())
                        .set(Charge::getRefundReason, reason)
                        .set(Charge::getRefundBy, operatorId));
                if (updated > 0) {
                    paymentService.refund(charge.getId(), charge.getPatientId(), charge.getAmount(),
                            operatorId, reason);
                }
            }
        }
    }

    private boolean isRegistrationCharge(Charge charge) {
        return charge.getRegId() != null && charge.getPresId() == null
                && charge.getExamOrderId() == null && charge.getRegFee() != null
                && charge.getRegFee().signum() > 0;
    }

    private boolean contains(String value, String keyword) {
        return value != null && value.toLowerCase().contains(keyword);
    }

    @Transactional
    public Long collect(CollectDTO dto, LoginUser user) {
        return doCollect(dto, user, 1);
    }

    @Transactional
    public Long collectSelf(CollectDTO dto, LoginUser user) {
        return doCollect(dto, user, 2);
    }

    private Long doCollect(CollectDTO dto, LoginUser user, int channel) {
        Prescription pres = presMapper.selectById(dto.presId());
        if (pres == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "处方不存在");
        }
        if (pres.getStatus() == 2) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该处方已缴费，请勿重复收费");
        }
        if (pres.getStatus() == 3) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该处方已发药，无需收费");
        }
        if (pres.getStatus() != 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该处方当前状态不可收费");
        }
        if (chargeMapper.selectCount(Wrappers.<Charge>lambdaQuery()
                .eq(Charge::getPresId, dto.presId())) > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该处方已生成收费单，请勿重复收费");
        }
        Registration reg = registrationMapper.selectById(pres.getRegId());
        if (reg == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "挂号记录不存在");
        }

        int updated = presMapper.update(null, Wrappers.<Prescription>lambdaUpdate()
                .eq(Prescription::getId, pres.getId())
                .eq(Prescription::getStatus, 1)
                .set(Prescription::getStatus, 2));
        if (updated == 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该处方已被收费，请刷新后重试");
        }

        BigDecimal regFee = hasSeparatedRegistrationCharge(reg.getId()) || reg.getRegFee() == null
                ? BigDecimal.ZERO : reg.getRegFee();
        BigDecimal presAmount = pres.getTotalAmount() == null ? BigDecimal.ZERO : pres.getTotalAmount();

        Charge charge = new Charge();
        charge.setChargeNo(nextChargeNo());
        charge.setPatientId(pres.getPatientId());
        charge.setRegId(pres.getRegId());
        charge.setPresId(pres.getId());
        charge.setRegFee(regFee);
        charge.setPresAmount(presAmount);
        charge.setAmount(regFee.add(presAmount));
        charge.setPayType(dto.payType());
        charge.setChannel(channel);
        charge.setPayStatus(2);
        charge.setCashierId(user == null ? null : user.getId());
        charge.setPayTime(LocalDateTime.now());
        chargeMapper.insert(charge);
        paymentService.record(charge.getId(), charge.getPatientId(), charge.getAmount(),
                charge.getPayType(), user == null ? null : user.getId(), "collect:" + pres.getId());
        auditLogService.record("CHARGE", "COLLECT", "CHARGE", charge.getId(),
                charge.getChargeNo(), user == null ? null : user.getId(),
                channel == 2 ? "患者自助缴费" : "窗口收费",
                "处方：待缴费；无收费单",
                "处方：已缴费；收费单：已支付；金额：" + charge.getAmount()
                        + "；支付方式：" + payTypeName(charge.getPayType()));
        try {
            Patient owner = patientMapper.selectById(pres.getPatientId());
            if (owner != null) experienceService.publish(owner.getUserId(), owner.getId(), "RX_PICKUP",
                    "处方已缴费，待取药", "处方 " + pres.getPresNo() + " 已缴费，请到药房窗口取药。",
                    "/patient/prescriptions", pres.getId());
        } catch (RuntimeException ignored) {
            // 消息写入失败不回滚收费主流程
        }
        return charge.getId();
    }

    public IPage<ChargeVO> page(long page, long size, String keyword, Integer payStatus, LocalDate date) {
        var wrapper = Wrappers.<Charge>lambdaQuery();
        if (payStatus != null) {
            wrapper.eq(Charge::getPayStatus, payStatus);
        }
        if (date != null) {
            LocalDateTime start = date.atStartOfDay();
            wrapper.ge(Charge::getPayTime, start).lt(Charge::getPayTime, start.plusDays(1));
        }
        if (StringUtils.hasText(keyword)) {
            wrapper.and(q -> q.like(Charge::getChargeNo, keyword));
        }
        wrapper.orderByDesc(Charge::getId);

        IPage<Charge> result = chargeMapper.selectPage(new Page<>(page, size), wrapper);
        List<Charge> records = result.getRecords();
        if (records.isEmpty()) {
            return result.convert(c -> toVO(c, null, null, null, null, null));
        }
        Map<Long, Patient> patients = patientMapper.selectBatchIds(
                        records.stream().map(Charge::getPatientId).distinct().toList())
                .stream().collect(Collectors.toMap(Patient::getId, Function.identity()));
        Map<Long, Registration> regs = registrationMapper.selectBatchIds(
                        records.stream().map(Charge::getRegId).distinct().toList())
                .stream().collect(Collectors.toMap(Registration::getId, Function.identity()));
        List<Long> presIds = records.stream().map(Charge::getPresId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, Prescription> presMap = presIds.isEmpty() ? Collections.emptyMap()
                : presMapper.selectBatchIds(presIds).stream()
                .collect(Collectors.toMap(Prescription::getId, Function.identity()));
        List<Long> userIds = records.stream()
                .flatMap(c -> java.util.stream.Stream.of(c.getCashierId(), c.getRefundBy()))
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, SysUser> users = userIds.isEmpty() ? Collections.emptyMap()
                : userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getId, Function.identity()));
        return result.convert(c -> toVO(c, patients.get(c.getPatientId()), regs.get(c.getRegId()),
                presMap.get(c.getPresId()), users.get(c.getCashierId()), users.get(c.getRefundBy())));
    }

    @Transactional
    public void refund(Long chargeId, String reason, LoginUser user) {
        Charge charge = chargeMapper.selectById(chargeId);
        if (charge == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "收费单不存在");
        }
        if (charge.getPayStatus() == 3) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该收费单已退费");
        }
        if (charge.getPayStatus() != 2) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该收费单未支付，不可退费");
        }
        Long operatorId = user == null ? null : user.getId();
        if (operatorId != null && operatorId.equals(charge.getCashierId())) {
            throw new BizException(ErrorCode.BIZ_ERROR,
                    "退费审核人与原收费操作人不能是同一账号，请由另一名挂号收费员办理");
        }
        Prescription pres = charge.getPresId() == null ? null
                : presMapper.selectById(charge.getPresId());
        if (pres != null && pres.getStatus() == 4) {
            throw new BizException(ErrorCode.BIZ_ERROR, "处方已退，不能重复退费");
        }

        String normalizedReason = StringUtils.hasText(reason) ? reason.trim() : "未填写原因";
        boolean returned = false;
        DrugReturnResultVO returnResult = null;
        if (pres != null && pres.getStatus() == 3) {
            returnResult = pharmacyService.returnDispensed(pres, operatorId, normalizedReason);
            returned = true;
        } else if (pres != null && pres.getStatus() == 2) {
            int presUpdated = presMapper.update(null, Wrappers.<Prescription>lambdaUpdate()
                    .eq(Prescription::getId, pres.getId())
                    .eq(Prescription::getStatus, 2)
                    .set(Prescription::getStatus, 4));
            if (presUpdated == 0) {
                throw new BizException(ErrorCode.BIZ_ERROR, "处方状态已变化，请刷新后重试");
            }
        } else if (pres != null) {
            throw new BizException(ErrorCode.BIZ_ERROR, "处方当前状态不可退费");
        }

        int updated = chargeMapper.update(null, Wrappers.<Charge>lambdaUpdate()
                .eq(Charge::getId, chargeId)
                .eq(Charge::getPayStatus, 2)
                .set(Charge::getPayStatus, 3)
                .set(Charge::getRefundTime, LocalDateTime.now())
                .set(Charge::getRefundReason, normalizedReason)
                .set(Charge::getRefundBy, operatorId));
        if (updated == 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "退费失败，请刷新后重试");
        }
        paymentService.refund(chargeId, charge.getPatientId(), charge.getAmount(),
                operatorId, normalizedReason);
        try {
            Patient owner = patientMapper.selectById(charge.getPatientId());
            if (owner != null) experienceService.publish(owner.getUserId(), owner.getId(), "REFUND",
                    "退费已完成", "收费单 " + charge.getChargeNo() + " 已退费 ¥"
                            + charge.getAmount() + "，款项将按原支付渠道退回。",
                    "/patient/prescriptions", chargeId);
        } catch (RuntimeException ignored) {
            // 消息写入失败不回滚退费主流程
        }
        RefundRequest pendingRequest = refundRequestMapper.selectOne(
                Wrappers.<RefundRequest>lambdaQuery()
                        .eq(RefundRequest::getChargeId, chargeId)
                        .eq(RefundRequest::getStatus, 1)
                        .eq(RefundRequest::getActiveFlag, 1)
                        .last("LIMIT 1"));
        if (pendingRequest != null) {
            SysUser reviewer = operatorId == null ? null : userMapper.selectById(operatorId);
            refundRequestMapper.update(null, Wrappers.<RefundRequest>lambdaUpdate()
                    .eq(RefundRequest::getId, pendingRequest.getId())
                    .eq(RefundRequest::getStatus, 1)
                    .set(RefundRequest::getStatus, 2)
                    .set(RefundRequest::getReviewerId, operatorId)
                    .set(RefundRequest::getReviewerName,
                            reviewer == null ? "收费窗口" : reviewer.getRealName())
                    .set(RefundRequest::getReviewTime, LocalDateTime.now())
                    .set(RefundRequest::getReviewRemark, "收费窗口直接审核并退费"));
        }

        auditLogService.record("CHARGE", "REFUND", "CHARGE", charge.getId(),
                charge.getChargeNo(), operatorId,
                returned ? "已退回药品并完成退费" : "未发药处方办理退费",
                "收费单：已支付；处方：" + (returned ? "已发药" : "已缴费"),
                "收费单：已退款；处方：已退；金额：" + charge.getAmount()
                        + (returned ? "；药品退回：" + returnResult.totalQuantity() : ""));
    }

    public Map<String, Object> today() {
        registrationLifecycle.expirePaymentDue();
        LocalDateTime start = LocalDate.now().atStartOfDay();
        long count = chargeMapper.selectCount(Wrappers.<Charge>lambdaQuery()
                .eq(Charge::getPayStatus, 2)
                .ge(Charge::getPayTime, start));
        long refundCount = chargeMapper.selectCount(Wrappers.<Charge>lambdaQuery()
                .eq(Charge::getPayStatus, 3)
                .ge(Charge::getRefundTime, start));
        List<Prescription> pendingPrescriptions = presMapper.selectList(
                Wrappers.<Prescription>lambdaQuery()
                        .eq(Prescription::getStatus, 1));
        List<RegistrationChargeVO> pendingRegistrationCharges =
                pendingRegistrationCharges(null, null);
        BigDecimal pendingPrescriptionAmount = pendingPrescriptions.isEmpty() ? BigDecimal.ZERO
                : pendingAmount(pendingPrescriptions);
        BigDecimal pendingRegistrationAmount = pendingRegistrationCharges.stream()
                .map(RegistrationChargeVO::totalAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        List<ExamOrder> pendingExams = examOrderMapper.selectList(Wrappers.<ExamOrder>lambdaQuery()
                .eq(ExamOrder::getStatus, 1));
        BigDecimal pendingExamAmount = pendingExams.stream().map(ExamOrder::getTotalAmount)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal allPendingAmount = pendingPrescriptionAmount
                .add(pendingRegistrationAmount).add(pendingExamAmount);
        long pendingRefundCount = refundRequestMapper.selectCount(
                Wrappers.<RefundRequest>lambdaQuery()
                        .eq(RefundRequest::getStatus, 1));
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("count", count);
        summary.put("amount", chargeMapper.sumPaidSince(start));
        summary.put("refundCount", refundCount);
        summary.put("refundAmount", chargeMapper.sumRefundedSince(start));
        summary.put("pendingCount", pendingPrescriptions.size() + pendingRegistrationCharges.size()
                + pendingExams.size());
        summary.put("pendingAmount", allPendingAmount);
        summary.put("pendingPrescriptionCount", pendingPrescriptions.size());
        summary.put("pendingPrescriptionAmount", pendingPrescriptionAmount);
        summary.put("pendingRegistrationCount", pendingRegistrationCharges.size());
        summary.put("pendingRegistrationAmount", pendingRegistrationAmount);
        summary.put("pendingExamCount", pendingExams.size());
        summary.put("pendingExamAmount", pendingExamAmount);
        summary.put("pendingRefundCount", pendingRefundCount);
        return summary;
    }

    private BigDecimal pendingAmount(List<Prescription> pending) {
        Map<Long, Registration> registrations = registrationMapper.selectBatchIds(
                        pending.stream().map(Prescription::getRegId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(Registration::getId, Function.identity()));
        BigDecimal amount = BigDecimal.ZERO;
        for (Prescription prescription : pending) {
            Registration registration = registrations.get(prescription.getRegId());
            BigDecimal prescriptionAmount = prescription.getTotalAmount() == null
                    ? BigDecimal.ZERO : prescription.getTotalAmount();
            BigDecimal registrationFee = registration == null || registration.getRegFee() == null
                    || hasSeparatedRegistrationCharge(registration.getId())
                    ? BigDecimal.ZERO : registration.getRegFee();
            amount = amount.add(prescriptionAmount).add(registrationFee);
        }
        return amount;
    }

    private String nextChargeNo() {
        return "C" + LocalDateTime.now().format(NO_FORMAT)
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }

    private String payTypeName(Integer payType) {
        return switch (payType == null ? 0 : payType) {
            case 1 -> "现金";
            case 2 -> "微信";
            case 3 -> "支付宝";
            case 4 -> "医保";
            default -> "未知方式";
        };
    }

    private PendingChargeVO toPendingVO(Prescription pres, Patient patient, Registration reg) {
        BigDecimal regFee = reg == null || reg.getRegFee() == null ? BigDecimal.ZERO : reg.getRegFee();
        BigDecimal presAmount = pres.getTotalAmount() == null ? BigDecimal.ZERO : pres.getTotalAmount();
        return new PendingChargeVO(pres.getId(), pres.getPresNo(),
                pres.getRegId(), reg == null ? null : reg.getRegNo(),
                pres.getPatientId(), patient == null ? null : patient.getName(),
                patient == null ? null : patient.getGender(),
                patient == null ? null : patient.getPhone(),
                pres.getDiagnosis(), regFee, presAmount, regFee.add(presAmount),
                pres.getCreateTime());
    }

    private ChargeVO toVO(Charge charge, Patient patient, Registration reg, Prescription pres,
                          SysUser cashier, SysUser refundUser) {
        return new ChargeVO(charge.getId(), charge.getChargeNo(), charge.getRegId(),
                reg == null ? null : reg.getRegNo(), charge.getPresId(),
                pres == null ? null : pres.getPresNo(),
                pres == null ? null : pres.getStatus(),
                patient == null ? null : patient.getName(),
                patient == null ? null : patient.getGender(),
                charge.getAmount(), charge.getRegFee(), charge.getPresAmount(),
                charge.getPayType(), charge.getChannel(), charge.getPayStatus(),
                cashier == null ? null : cashier.getRealName(),
                charge.getPayTime(), charge.getRefundTime(), charge.getRefundReason(),
                refundUser == null ? null : refundUser.getRealName());
    }
}
