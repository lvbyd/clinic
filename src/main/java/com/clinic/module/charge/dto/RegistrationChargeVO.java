package com.clinic.module.charge.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record RegistrationChargeVO(
        Long chargeId,
        String chargeNo,
        Long regId,
        String regNo,
        Long patientId,
        String patientName,
        Integer patientGender,
        String patientPhone,
        BigDecimal regFee,
        BigDecimal totalAmount,
        LocalDateTime createTime,
        LocalDateTime paymentDeadline
) {
}
