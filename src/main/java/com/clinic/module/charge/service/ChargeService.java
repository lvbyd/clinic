package com.clinic.module.charge.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.charge.dto.ChargeVO;
import com.clinic.module.charge.dto.CollectDTO;
import com.clinic.module.charge.dto.PendingChargeVO;
import com.clinic.module.charge.entity.Charge;
import com.clinic.module.charge.mapper.ChargeMapper;
import com.clinic.module.clinic.entity.Prescription;
import com.clinic.module.clinic.mapper.PrescriptionMapper;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.registration.entity.Registration;
import com.clinic.module.registration.mapper.RegistrationMapper;
import com.clinic.module.system.entity.SysUser;
import com.clinic.module.system.mapper.SysUserMapper;
import com.clinic.security.LoginUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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

    public ChargeService(ChargeMapper chargeMapper, PrescriptionMapper presMapper,
                         PatientMapper patientMapper, RegistrationMapper registrationMapper,
                         SysUserMapper userMapper) {
        this.chargeMapper = chargeMapper;
        this.presMapper = presMapper;
        this.patientMapper = patientMapper;
        this.registrationMapper = registrationMapper;
        this.userMapper = userMapper;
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

        BigDecimal regFee = reg.getRegFee() == null ? BigDecimal.ZERO : reg.getRegFee();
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
        Prescription pres = charge.getPresId() == null ? null
                : presMapper.selectById(charge.getPresId());
        if (pres != null && pres.getStatus() == 3) {
            throw new BizException(ErrorCode.BIZ_ERROR, "处方已发药，需先完成退药后才能退费");
        }
        if (pres != null && pres.getStatus() == 4) {
            throw new BizException(ErrorCode.BIZ_ERROR, "处方已退，不能重复退费");
        }

        int updated = chargeMapper.update(null, Wrappers.<Charge>lambdaUpdate()
                .eq(Charge::getId, chargeId)
                .eq(Charge::getPayStatus, 2)
                .set(Charge::getPayStatus, 3)
                .set(Charge::getRefundTime, LocalDateTime.now())
                .set(Charge::getRefundReason, reason)
                .set(Charge::getRefundBy, user == null ? null : user.getId()));
        if (updated == 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "退费失败，请刷新后重试");
        }
        if (pres != null && pres.getStatus() == 2) {
            pres.setStatus(4);
            presMapper.updateById(pres);
        }
    }

    public Map<String, Object> today() {
        LocalDateTime start = LocalDate.now().atStartOfDay();
        long count = chargeMapper.selectCount(Wrappers.<Charge>lambdaQuery()
                .eq(Charge::getPayStatus, 2)
                .ge(Charge::getPayTime, start));
        long refundCount = chargeMapper.selectCount(Wrappers.<Charge>lambdaQuery()
                .eq(Charge::getPayStatus, 3)
                .ge(Charge::getRefundTime, start));
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("count", count);
        summary.put("amount", chargeMapper.sumPaidSince(start));
        summary.put("refundCount", refundCount);
        summary.put("refundAmount", chargeMapper.sumRefundedSince(start));
        return summary;
    }

    private String nextChargeNo() {
        return "C" + LocalDateTime.now().format(NO_FORMAT)
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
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
                patient == null ? null : patient.getName(),
                patient == null ? null : patient.getGender(),
                charge.getAmount(), charge.getRegFee(), charge.getPresAmount(),
                charge.getPayType(), charge.getChannel(), charge.getPayStatus(),
                cashier == null ? null : cashier.getRealName(),
                charge.getPayTime(), charge.getRefundTime(), charge.getRefundReason(),
                refundUser == null ? null : refundUser.getRealName());
    }
}
