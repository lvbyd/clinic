package com.clinic.module.patient.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record PatientRegistrationVO(
        Long regId,
        String regNo,
        String deptName,
        String doctorName,
        LocalDate workDate,
        String timeSlot,
        BigDecimal regFee,
        Integer visitStatus,
        LocalDateTime regTime,
        Integer source,
        Long followUpOfRegId,
        String followUpReason
) {
}
