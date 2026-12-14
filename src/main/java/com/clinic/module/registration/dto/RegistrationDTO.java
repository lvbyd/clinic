package com.clinic.module.registration.dto;

import jakarta.validation.constraints.NotNull;

public record RegistrationDTO(
        @NotNull(message = "请选择患者") Long patientId,
        @NotNull(message = "请选择号源") Long scheduleId,
        Integer source
) {
}
