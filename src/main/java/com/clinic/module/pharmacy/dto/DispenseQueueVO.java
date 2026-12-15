package com.clinic.module.pharmacy.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record DispenseQueueVO(
        Long presId,
        String presNo,
        Long regId,
        String patientName,
        String doctorName,
        String diagnosis,
        BigDecimal totalAmount,
        Integer status,
        Integer itemCount,
        Boolean shortage,
        Boolean nearExpiry,
        LocalDateTime createTime
) {
}
