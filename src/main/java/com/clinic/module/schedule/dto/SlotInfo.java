package com.clinic.module.schedule.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record SlotInfo(
        Long scheduleId,
        Long doctorId,
        Long deptId,
        BigDecimal regFee,
        LocalDate workDate,
        String timeSlot
) {
}
