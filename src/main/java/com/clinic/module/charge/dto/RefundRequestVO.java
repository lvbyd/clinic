package com.clinic.module.charge.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record RefundRequestVO(
        Long id,
        String requestNo,
        Long chargeId,
        String chargeNo,
        String presNo,
        Integer presStatus,
        String patientName,
        String patientPhone,
        BigDecimal amount,
        String reason,
        Integer status,
        LocalDateTime applyTime,
        String reviewerName,
        LocalDateTime reviewTime,
        String reviewRemark
) {
}
