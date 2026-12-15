package com.clinic.module.patient.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record BindExistingProfileDTO(
        @NotBlank(message = "请输入门诊档案姓名")
        @Size(max = 64, message = "姓名过长") String realName,
        @NotBlank(message = "请输入门诊档案手机号")
        @Pattern(regexp = "^1\\d{10}$", message = "手机号格式不正确") String phone,
        @NotBlank(message = "请输入门诊档案身份证号")
        @Pattern(regexp = "^\\d{17}[\\dXx]$", message = "身份证号为 18 位") String idCard,
        @NotBlank(message = "请输入当前登录密码") String currentPassword
) {
}
