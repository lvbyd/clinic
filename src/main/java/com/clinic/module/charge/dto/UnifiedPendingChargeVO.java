package com.clinic.module.charge.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record UnifiedPendingChargeVO(
        String chargeKind,
        Long chargeId,
        Long presId,
        Long examOrderId,
        String presNo,
        String bizNo,
        String chargeNo,
        Long regId,
        String regNo,
        Long patientId,
        String patientName,
        Integer patientGender,
        String patientPhone,
        String diagnosis,
        String displayName,
        BigDecimal regFee,
        BigDecimal presAmount,
        BigDecimal examAmount,
        BigDecimal totalAmount,
        LocalDateTime createTime,
        LocalDateTime paymentDeadline,
        boolean fastingRequired,
        List<PendingChargeLineVO> items
) {
}
