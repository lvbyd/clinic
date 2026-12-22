package com.clinic.module.patient.dto;

import java.time.LocalDate;

public record PatientProfileVO(
        Long id,
        String name,
        Integer gender,
        LocalDate birthday,
        String idCard,
        String phone,
        String address,
        String allergyHistory,
        String username,
        String loginPhone
) {
}
