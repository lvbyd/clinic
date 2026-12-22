package com.clinic.module.registration.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record RegistrationVO(
        Long id,
        String regNo,
        Long patientId,
        String patientName,
        Integer patientGender,
        String patientPhone,
        String idCard,
        String allergyHistory,
        Long doctorId,
        String doctorName,
        Long deptId,
        String deptName,
        Long scheduleId,
        LocalDate workDate,
        String timeSlot,
        BigDecimal regFee,
        Integer source,
        Integer visitStatus,
        LocalDateTime regTime,
        LocalDateTime cancelTime,
        String cancelReason,
        Long followUpOfRegId,
        String followUpReason,
        LocalDateTime completedTime,
        LocalDateTime validUntil,
        Integer rescheduleCount,
        LocalDateTime paymentDeadline,
        LocalDateTime checkinTime,
        Integer queueNo
) {
}
