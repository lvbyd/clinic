package com.clinic.module.clinic.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record FollowUpSlotVO(
        Long scheduleId,
        LocalDate workDate,
        String timeSlot,
        BigDecimal regFee,
        int remainNum,
        boolean available,
        String unavailableReason
) {
}
