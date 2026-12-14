package com.clinic.module.clinic.dto;

import java.math.BigDecimal;

public record PrescriptionItemVO(
        Long medicineId,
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
