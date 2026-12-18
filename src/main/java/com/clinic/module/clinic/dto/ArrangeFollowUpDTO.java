package com.clinic.module.clinic.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ArrangeFollowUpDTO(
        @NotNull(message = "请选择复诊号源") Long scheduleId,
        @Size(max = 255, message = "复诊原因不能超过 255 字") String reason
) {
}
