package com.clinic.module.clinic.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record QueueVO(
        Long regId,
        String regNo,
        Long patientId,
        String patientName,
        Integer patientGender,
        Integer patientAge,
        String patientPhone,
        String idCard,
        String allergyHistory,
        Long doctorId,
        String doctorName,
        Long deptId,
        String deptName,
        LocalDate workDate,
        String timeSlot,
        Integer visitStatus,
        LocalDateTime regTime,
        boolean canManage,
        LocalDateTime validUntil,
        LocalDateTime checkinTime,
        LocalDateTime completedTime,
        Integer rescheduleCount,
        Integer remainingDays,
        boolean feePaid,
        boolean canStart,
        boolean canSupplement,
        Long recordId,
        String diagnosisSummary,
        Integer examinationCount,
        Integer prescriptionCount,
        String reportStatus,
        Integer readyReportCount
) {
}
