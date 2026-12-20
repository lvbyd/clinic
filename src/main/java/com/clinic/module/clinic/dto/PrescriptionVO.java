package com.clinic.module.clinic.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record PrescriptionVO(
        Long id,
        String presNo,
        Long regId,
        String patientName,
        String doctorName,
        String diagnosis,
        String advice,
        BigDecimal totalAmount,
        Integer status,
        LocalDateTime createTime,
        List<PrescriptionItemVO> items,
        LocalDateTime paidTime,
        LocalDateTime dispensedTime,
        String regNo
) {
}
