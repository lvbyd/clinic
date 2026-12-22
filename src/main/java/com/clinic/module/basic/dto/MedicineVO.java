package com.clinic.module.basic.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record MedicineVO(
        Long id,
        String medCode,
        String medName,
        String genericName,
        String spec,
        String unit,
        String type,
        String manufacturer,
        Integer prescriptionType,
        BigDecimal price,
        Integer warnStock,
        Integer stockTotal,
        Integer status,
        LocalDateTime createTime
) {
}
