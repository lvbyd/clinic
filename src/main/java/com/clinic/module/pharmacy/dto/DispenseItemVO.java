package com.clinic.module.pharmacy.dto;

import java.math.BigDecimal;

public record DispenseItemVO(
        Long medicineId,
        String medicineName,
        String spec,
        String unit,
        Integer quantity,
        BigDecimal unitPrice,
        BigDecimal subtotal,
        Integer stockTotal,
        Integer availableQuantity,
        Boolean shortage
) {
}
