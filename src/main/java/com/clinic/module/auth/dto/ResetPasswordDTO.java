package com.clinic.module.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ResetPasswordDTO(
        @NotBlank(message = "请输入姓名") @Size(max = 64, message = "姓名过长") String realName,
        @NotBlank(message = "请输入手机号")
        @Pattern(regexp = "^1\\d{10}$", message = "手机号格式不正确") String phone,
        @NotBlank(message = "请输入身份证号")
        @Pattern(regexp = "^\\d{17}[\\dXx]$", message = "身份证号为 18 位") String idCard,
        @NotBlank(message = "请输入新密码")
        @Size(min = 6, max = 20, message = "密码长度 6~20 位") String newPassword
) {
}
