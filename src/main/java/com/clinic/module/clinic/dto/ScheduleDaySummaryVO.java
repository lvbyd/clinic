package com.clinic.module.clinic.dto;

import java.time.LocalDate;

public record ScheduleDaySummaryVO(
        LocalDate date,
        long totalCount,
        long pendingCount,
        long completedCount,
        int remainNum,
        boolean hasSchedule
) {
}
