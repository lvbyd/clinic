package com.clinic.module.charge.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.audit.service.AuditLogService;
import com.clinic.module.basic.entity.Patient;
import com.clinic.module.basic.mapper.PatientMapper;
import com.clinic.module.charge.dto.CreateRefundRequestDTO;
import com.clinic.module.charge.dto.RefundRequestVO;
import com.clinic.module.charge.dto.ReviewRefundRequestDTO;
import com.clinic.module.charge.entity.Charge;
import com.clinic.module.charge.entity.RefundRequest;
import com.clinic.module.charge.mapper.ChargeMapper;
import com.clinic.module.charge.mapper.RefundRequestMapper;
import com.clinic.module.clinic.entity.Prescription;
import com.clinic.module.clinic.mapper.PrescriptionMapper;
import com.clinic.module.system.entity.SysUser;
import com.clinic.module.system.mapper.SysUserMapper;
import com.clinic.security.LoginUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class RefundRequestService {

    private static final DateTimeFormatter NO_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final RefundRequestMapper mapper;
    private final ChargeMapper chargeMapper;
    private final PrescriptionMapper presMapper;
    private final PatientMapper patientMapper;
    private final SysUserMapper userMapper;
    private final ChargeService chargeService;
    private final AuditLogService auditLogService;

    public RefundRequestService(RefundRequestMapper mapper, ChargeMapper chargeMapper,
                                PrescriptionMapper presMapper, PatientMapper patientMapper,
                                SysUserMapper userMapper, ChargeService chargeService,
                                AuditLogService auditLogService) {
        this.mapper = mapper;
        this.chargeMapper = chargeMapper;
        this.presMapper = presMapper;
        this.patientMapper = patientMapper;
        this.userMapper = userMapper;
        this.chargeService = chargeService;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public Long create(CreateRefundRequestDTO dto, Long patientId, LoginUser user) {
        Charge charge = chargeMapper.selectById(dto.chargeId());
        if (charge == null || !patientId.equals(charge.getPatientId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "收费单不存在或不属于当前账号");
        }
        if (charge.getPayStatus() != 2) {
            throw new BizException(ErrorCode.BIZ_ERROR, "只有已支付的收费单可以申请退费");
        }
        Prescription pres = charge.getPresId() == null ? null : presMapper.selectById(charge.getPresId());
        if (pres == null || (pres.getStatus() != 2 && pres.getStatus() != 3)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该处方当前状态不可申请退费");
        }
        long active = mapper.selectCount(Wrappers.<RefundRequest>lambdaQuery()
                .eq(RefundRequest::getChargeId, charge.getId())
                .eq(RefundRequest::getActiveFlag, 1));
        if (active > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该收费单已有待审核或已通过的退费申请");
        }

        RefundRequest request = new RefundRequest();
        request.setRequestNo(nextRequestNo());
        request.setChargeId(charge.getId());
        request.setPatientId(patientId);
        request.setPresId(pres.getId());
        request.setReason(dto.reason().trim());
        request.setStatus(1);
        request.setActiveFlag(1);
        request.setApplicantId(user.getId());
        request.setApplyTime(LocalDateTime.now());
        request.setCreateBy(user.getUsername());
        try {
            mapper.insert(request);
        } catch (org.springframework.dao.DuplicateKeyException e) {
            throw new BizException(ErrorCode.BIZ_ERROR, "退费申请已提交，请勿重复操作");
        }
        auditLogService.record("CHARGE", "REFUND_APPLY", "REFUND_REQUEST", request.getId(),
                request.getRequestNo(), user.getId(), "患者提交退费申请",
                "收费单：已支付；无有效申请",
                "退费申请：待审核；原因：" + request.getReason());
        return request.getId();
    }

    public IPage<RefundRequestVO> page(long page, long size, Integer status, String keyword) {
        var wrapper = Wrappers.<RefundRequest>lambdaQuery();
        if (status != null) {
            wrapper.eq(RefundRequest::getStatus, status);
        }
        if (StringUtils.hasText(keyword)) {
            List<Long> patientIds = patientMapper.selectList(Wrappers.<Patient>lambdaQuery()
                            .like(Patient::getName, keyword).or().like(Patient::getPhone, keyword))
                    .stream().map(Patient::getId).toList();
            List<Long> chargeIds = chargeMapper.selectList(Wrappers.<Charge>lambdaQuery()
                            .like(Charge::getChargeNo, keyword))
                    .stream().map(Charge::getId).toList();
            wrapper.and(q -> {
                q.like(RefundRequest::getRequestNo, keyword);
                if (!patientIds.isEmpty()) {
                    q.or().in(RefundRequest::getPatientId, patientIds);
                }
                if (!chargeIds.isEmpty()) {
                    q.or().in(RefundRequest::getChargeId, chargeIds);
                }
            });
        }
        wrapper.orderByAsc(RefundRequest::getStatus).orderByDesc(RefundRequest::getApplyTime);

        IPage<RefundRequest> result = mapper.selectPage(new Page<>(page, size), wrapper);
        List<RefundRequest> records = result.getRecords();
        if (records.isEmpty()) {
            return result.convert(r -> toVO(r, null, null, null));
        }
        Map<Long, Patient> patients = patientMapper.selectBatchIds(
                        records.stream().map(RefundRequest::getPatientId).distinct().toList())
                .stream().collect(Collectors.toMap(Patient::getId, Function.identity()));
        Map<Long, Charge> charges = chargeMapper.selectBatchIds(
                        records.stream().map(RefundRequest::getChargeId).distinct().toList())
                .stream().collect(Collectors.toMap(Charge::getId, Function.identity()));
        Map<Long, Prescription> prescriptions = presMapper.selectBatchIds(
                        records.stream().map(RefundRequest::getPresId).distinct().toList())
                .stream().collect(Collectors.toMap(Prescription::getId, Function.identity()));
        return result.convert(r -> toVO(r, patients.get(r.getPatientId()),
                charges.get(r.getChargeId()), prescriptions.get(r.getPresId())));
    }

    @Transactional
    public void approve(Long id, ReviewRefundRequestDTO dto, LoginUser reviewer) {
        RefundRequest request = require(id);
        if (request.getStatus() != 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该申请已审核，请刷新后重试");
        }
        SysUser user = userMapper.selectById(reviewer.getId());
        String reviewerName = user == null ? reviewer.getUsername() : user.getRealName();
        String remark = normalizeRemark(dto, "审核通过");
        LocalDateTime now = LocalDateTime.now();
        int claimed = mapper.update(null, Wrappers.<RefundRequest>lambdaUpdate()
                .eq(RefundRequest::getId, id)
                .eq(RefundRequest::getStatus, 1)
                .set(RefundRequest::getStatus, 2)
                .set(RefundRequest::getReviewerId, reviewer.getId())
                .set(RefundRequest::getReviewerName, reviewerName)
                .set(RefundRequest::getReviewTime, now)
                .set(RefundRequest::getReviewRemark, remark));
        if (claimed == 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该申请已被其他人员处理");
        }

        chargeService.refund(request.getChargeId(), "患者申请退费：" + request.getReason(), reviewer);
        auditLogService.record("CHARGE", "REFUND_APPROVE", "REFUND_REQUEST", request.getId(),
                request.getRequestNo(), reviewer.getId(), "审核通过患者退费申请",
                "退费申请：待审核", "退费申请：已通过；审核意见：" + remark);
    }

    @Transactional
    public void reject(Long id, ReviewRefundRequestDTO dto, LoginUser reviewer) {
        RefundRequest request = require(id);
        if (request.getStatus() != 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该申请已审核，请刷新后重试");
        }
        String remark = normalizeRemark(dto, "审核不通过");
        SysUser user = userMapper.selectById(reviewer.getId());
        String reviewerName = user == null ? reviewer.getUsername() : user.getRealName();
        int updated = mapper.update(null, Wrappers.<RefundRequest>lambdaUpdate()
                .eq(RefundRequest::getId, id)
                .eq(RefundRequest::getStatus, 1)
                .set(RefundRequest::getStatus, 3)
                .set(RefundRequest::getActiveFlag, null)
                .set(RefundRequest::getReviewerId, reviewer.getId())
                .set(RefundRequest::getReviewerName, reviewerName)
                .set(RefundRequest::getReviewTime, LocalDateTime.now())
                .set(RefundRequest::getReviewRemark, remark));
        if (updated == 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该申请已被其他人员处理");
        }
        auditLogService.record("CHARGE", "REFUND_REJECT", "REFUND_REQUEST", request.getId(),
                request.getRequestNo(), reviewer.getId(), "驳回患者退费申请",
                "退费申请：待审核", "退费申请：已拒绝；审核意见：" + remark);
    }

    private RefundRequest require(Long id) {
        RefundRequest request = mapper.selectById(id);
        if (request == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "退费申请不存在");
        }
        return request;
    }

    private String normalizeRemark(ReviewRefundRequestDTO dto, String fallback) {
        return dto != null && StringUtils.hasText(dto.remark()) ? dto.remark().trim() : fallback;
    }

    private String nextRequestNo() {
        return "RR" + LocalDateTime.now().format(NO_FORMAT)
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }

    private RefundRequestVO toVO(RefundRequest r, Patient patient, Charge charge, Prescription pres) {
        return new RefundRequestVO(r.getId(), r.getRequestNo(), r.getChargeId(),
                charge == null ? null : charge.getChargeNo(),
                pres == null ? null : pres.getPresNo(),
                pres == null ? null : pres.getStatus(),
                patient == null ? null : patient.getName(),
                patient == null ? null : patient.getPhone(),
                charge == null ? null : charge.getAmount(),
                r.getReason(), r.getStatus(), r.getApplyTime(), r.getReviewerName(),
                r.getReviewTime(), r.getReviewRemark());
    }
}
