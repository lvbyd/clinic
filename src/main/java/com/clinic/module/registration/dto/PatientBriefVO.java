package com.clinic.module.registration.dto;

import java.time.LocalDate;

public record PatientBriefVO(
        Long id,
        String name,
        Integer gender,
        LocalDate birthday,
        String idCard,
        String phone,
        String allergyHistory
) {
}
