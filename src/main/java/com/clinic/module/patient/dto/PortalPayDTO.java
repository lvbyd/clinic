package com.clinic.module.patient.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record PortalPayDTO(
        @NotNull(message = "请选择处方") Long presId,
        @NotNull(message = "请选择支付方式") @Min(value = 1, message = "支付方式不合法")
        @Max(value = 4, message = "支付方式不合法") Integer payType
) {
}
