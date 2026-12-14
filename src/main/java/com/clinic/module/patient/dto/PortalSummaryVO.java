package com.clinic.module.patient.dto;

import java.math.BigDecimal;

public record PortalSummaryVO(
        long waitingCount,
        long pendingChargeCount,
        BigDecimal pendingChargeAmount,
        long completedCount
) {
}
