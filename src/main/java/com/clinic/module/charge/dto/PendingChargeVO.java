package com.clinic.module.charge.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PendingChargeVO(
        Long presId,
        String presNo,
        Long regId,
        String regNo,
        Long patientId,
        String patientName,
        Integer patientGender,
        String patientPhone,
        String diagnosis,
        BigDecimal regFee,
        BigDecimal presAmount,
        BigDecimal totalAmount,
        LocalDateTime createTime
) {
}
