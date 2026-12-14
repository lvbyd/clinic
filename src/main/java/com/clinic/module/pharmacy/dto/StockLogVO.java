package com.clinic.module.pharmacy.dto;

import java.time.LocalDateTime;

public record StockLogVO(
        Long id,
        Long medicineId,
        String medicineName,
        String batchNo,
        Integer type,
        Integer quantity,
        String bizNo,
        String operatorName,
        String remark,
        LocalDateTime createTime
) {
}
