package com.clinic.module.patient.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PatientChargeVO(
        Long id,
        String chargeNo,
        BigDecimal amount,
        Integer payType,
        Integer channel,
        Integer payStatus,
        Integer presStatus,
        LocalDateTime payTime,
        LocalDateTime refundTime,
        String refundReason,
        com.clinic.module.charge.dto.RefundRequestBriefVO refundRequest
) {
}
