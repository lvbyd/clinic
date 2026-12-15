package com.clinic.module.charge.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateRefundRequestDTO(
        @NotNull(message = "请选择缴费记录") Long chargeId,
        @NotBlank(message = "请填写退费原因")
        @Size(max = 255, message = "退费原因不能超过 255 字") String reason
) {
}
