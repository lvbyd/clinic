package com.clinic.module.clinic.dto;

import java.math.BigDecimal;

public record MedicineOptionVO(
        Long id,
        String medCode,
        String medName,
        String spec,
        String unit,
        String type,
        BigDecimal price,
        Integer stockTotal
) {
}
