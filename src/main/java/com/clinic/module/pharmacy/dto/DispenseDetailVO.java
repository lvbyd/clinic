package com.clinic.module.pharmacy.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record DispenseDetailVO(
        Long presId,
        String presNo,
        String regNo,
        String patientName,
        Integer patientGender,
        String patientPhone,
        String allergyHistory,
        String doctorName,
        String deptName,
        String diagnosis,
        String advice,
        BigDecimal totalAmount,
        Integer status,
        LocalDateTime createTime,
        List<DispenseItemVO> items
) {
}
