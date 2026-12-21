package com.clinic.module.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateUserDTO(
        @NotBlank(message = "请输入登录账号")
        @Pattern(regexp = "^[A-Za-z0-9_]{3,32}$", message = "登录账号只能包含字母、数字和下划线，长度 3~32 位")
        String username,

        @Size(max = 32, message = "姓名长度不能超过 32 位")
        String realName,

        @NotBlank(message = "请输入手机号")
        @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
        String phone,

        @NotNull(message = "请选择角色")
        Long roleId,

        @Size(max = 20, message = "密码长度不能超过 20 位")
        String password,

        Long employeeId
) {
}
