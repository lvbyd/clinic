package com.clinic.module.schedule.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ScheduleBatchDTO(
        @NotNull(message = "请选择医生") Long doctorId,
        @NotNull(message = "请选择开始日期") LocalDate startDate,
        @NotNull(message = "请选择结束日期") LocalDate endDate,
        @NotEmpty(message = "请至少选择一个时段") List<String> timeSlots,
        @NotNull(message = "号源数量不能为空") @Min(value = 1, message = "号源数量至少为 1")
        @Max(value = 200, message = "号源数量不能超过 200") Integer totalNum,
        BigDecimal regFee
) {
}
