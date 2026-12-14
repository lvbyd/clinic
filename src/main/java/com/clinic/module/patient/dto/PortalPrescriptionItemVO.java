package com.clinic.module.patient.dto;

import java.math.BigDecimal;

public record PortalPrescriptionItemVO(
        String medicineName,
        String spec,
        Integer quantity,
        BigDecimal unitPrice,
        String dosage,
        String frequency,
        Integer days,
        BigDecimal subtotal
) {
}
