package com.clinic.module.clinic.dto;

import java.math.BigDecimal;

public record CompletionAlertVO(
        Long id,
        String no,
        BigDecimal amount,
        String status
) {
}
