package com.clinic.module.clinic.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record FollowUpResultVO(
        Long regId,
        String regNo,
        Long originalRegId,
        LocalDate workDate,
        String timeSlot,
        String doctorName,
        String deptName,
        String reason,
        LocalDateTime regTime,
        boolean alreadyExisted
) {
}
