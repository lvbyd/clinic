package com.clinic.module.clinic.dto;

import java.math.BigDecimal;
import java.util.List;

public record CompletionCheckVO(
        boolean diagnosisMissing,
        List<CompletionAlertVO> unreportedExams,
        List<CompletionAlertVO> unpaidCharges,
        BigDecimal totalUnpaid
) {
    public boolean requiresConfirmation() {
        return !unreportedExams.isEmpty() || !unpaidCharges.isEmpty();
    }
}
