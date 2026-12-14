package com.clinic.module.pharmacy.dto;

import java.time.LocalDate;

public record BatchVO(
        Long id,
        Long medicineId,
        String medicineName,
        String batchNo,
        LocalDate productionDate,
        LocalDate expireDate,
        Integer quantity,
        Long expireDays,
        Integer state
) {
}
