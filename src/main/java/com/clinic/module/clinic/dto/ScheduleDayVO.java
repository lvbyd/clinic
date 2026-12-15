package com.clinic.module.clinic.dto;

import java.time.LocalDate;
import java.util.List;

public record ScheduleDayVO(
        LocalDate date,
        long totalCount,
        long pendingCount,
        long completedCount,
        int remainNum,
        boolean hasSchedule,
        LocalDate nextScheduleDate,
        List<ScheduleGroupVO> groups
) {
}
