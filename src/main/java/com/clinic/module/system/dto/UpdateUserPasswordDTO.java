package com.clinic.module.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateUserPasswordDTO(
        @NotBlank(message = "请输入新密码")
        @Size(min = 6, max = 20, message = "密码长度 6~20 位")
        String newPassword
) {
}
