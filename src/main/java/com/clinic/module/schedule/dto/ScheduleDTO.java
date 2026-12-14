package com.clinic.module.schedule.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ScheduleDTO(
        @NotNull(message = "请选择医生") Long doctorId,
        @NotNull(message = "请选择出诊日期") LocalDate workDate,
        @NotNull(message = "请选择时段") String timeSlot,
        @NotNull(message = "号源数量不能为空") @Min(value = 1, message = "号源数量至少为 1")
        @Max(value = 200, message = "号源数量不能超过 200") Integer totalNum,
        BigDecimal regFee
) {
}
