package com.clinic.module.patient.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record PatientPrescriptionVO(
        Long presId,
        String presNo,
        Long regId,
        String doctorName,
        String deptName,
        String diagnosis,
        String advice,
        BigDecimal regFee,
        BigDecimal presAmount,
        BigDecimal totalAmount,
        Integer status,
        LocalDateTime createTime,
        List<PortalPrescriptionItemVO> items
) {
}
