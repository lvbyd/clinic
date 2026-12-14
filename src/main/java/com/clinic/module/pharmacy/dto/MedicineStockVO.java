package com.clinic.module.pharmacy.dto;

import java.math.BigDecimal;

public record MedicineStockVO(
        Long id,
        String medCode,
        String medName,
        String spec,
        String unit,
        String type,
        BigDecimal price,
        Integer stockTotal,
        Integer warnStock,
        Boolean warn,
        Long batchCount,
        Long nearExpiryCount,
        Long expiredCount
) {
}
