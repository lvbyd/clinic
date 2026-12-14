package com.clinic.module.basic.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record PatientDTO(
        @NotBlank(message = "姓名不能为空") @Size(max = 64, message = "姓名过长") String name,
        Integer gender,
        LocalDate birthday,
        @Size(max = 18, message = "身份证号应为 18 位") String idCard,
        @Size(max = 20, message = "手机号过长") String phone,
        @Size(max = 200, message = "住址过长") String address,
        @Size(max = 255, message = "过敏史过长") String allergyHistory
) {
}
