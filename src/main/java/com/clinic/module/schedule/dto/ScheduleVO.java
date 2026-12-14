package com.clinic.module.schedule.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record ScheduleVO(
        Long id,
        Long doctorId,
        String doctorName,
        String doctorTitle,
        Long deptId,
        String deptName,
        LocalDate workDate,
        String timeSlot,
        Integer totalNum,
        Integer remainNum,
        BigDecimal regFee,
        Integer status,
        LocalDateTime createTime
) {
}
