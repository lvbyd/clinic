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
        boolean canManage
) {
}
