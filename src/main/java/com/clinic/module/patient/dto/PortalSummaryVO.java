package com.clinic.module.patient.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PortalSummaryVO(
        long waitingCount,
        long pendingChargeCount,
        BigDecimal pendingChargeAmount,
        long completedCount,
        long readyPickupCount,
        NextRegistration nextRegistration
) {
    public record NextRegistration(
            Long regId,
            String deptName,
            String doctorName,
            LocalDate workDate,
            String timeSlot,
            Integer visitStatus
    ) {
    }
}
