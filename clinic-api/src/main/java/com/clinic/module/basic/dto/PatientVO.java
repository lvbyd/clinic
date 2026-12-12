package com.clinic.module.basic.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record PatientVO(
        Long id,
        String name,
        Integer gender,
        LocalDate birthday,
        String idCard,
        String phone,
        String address,
        String allergyHistory,
        LocalDateTime createTime
) {
}
