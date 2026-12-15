package com.clinic.module.system.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateUserStatusDTO(
        @NotNull(message = "请选择账号状态")
        Integer status
) {
}
