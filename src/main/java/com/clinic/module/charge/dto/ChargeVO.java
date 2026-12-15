package com.clinic.module.charge.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ChargeVO(
        Long id,
        String chargeNo,
        Long regId,
        String regNo,
        Long presId,
        String presNo,
        Integer presStatus,
        String patientName,
        Integer patientGender,
        BigDecimal amount,
        BigDecimal regFee,
        BigDecimal presAmount,
        Integer payType,
        Integer channel,
        Integer payStatus,
        String cashierName,
        LocalDateTime payTime,
        LocalDateTime refundTime,
        String refundReason,
        String refundName
) {
}
