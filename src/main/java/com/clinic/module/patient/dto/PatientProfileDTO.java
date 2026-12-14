package com.clinic.module.patient.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PatientProfileDTO(
        @Pattern(regexp = "^1\\d{10}$", message = "手机号格式不正确") String phone,
        @Size(max = 200, message = "住址过长") String address,
        @Size(max = 255, message = "过敏史过长") String allergyHistory
) {
}
