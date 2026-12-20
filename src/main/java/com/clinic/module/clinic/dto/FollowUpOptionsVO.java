package com.clinic.module.clinic.dto;

import java.time.LocalDate;
import java.util.List;

public record FollowUpOptionsVO(
        Long originalRegId,
        String originalRegNo,
        Long doctorId,
        String doctorName,
        String deptName,
        List<LocalDate> dates,
        List<FollowUpSlotVO> slots,
        Long existingFollowUpRegId,
        String existingFollowUpRegNo,
        LocalDate existingWorkDate,
        String existingTimeSlot,
        String existingReason
) {
}
