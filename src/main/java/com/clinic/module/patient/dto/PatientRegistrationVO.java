package com.clinic.module.patient.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record PatientRegistrationVO(
        Long regId,
        String regNo,
        String deptName,
        String doctorName,
        Long deptId,
        Long doctorId,
        LocalDate workDate,
        String timeSlot,
        BigDecimal regFee,
        Integer visitStatus,
        LocalDateTime regTime,
        Integer source,
        Long followUpOfRegId,
        String followUpReason,
        LocalDateTime completedTime,
        LocalDateTime validUntil,
        Integer rescheduleCount,
        Integer remainingDays,
        boolean checkedIn,
        boolean feePaid,
        boolean expired,
        boolean noShow,
        boolean canReschedule,
        LocalDateTime paymentDeadline,
        boolean paymentPending
) {
}
