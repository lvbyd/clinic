package com.clinic.module.clinic.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record VisitCompletionVO(
        Long regId,
        LocalDateTime completedTime,
        boolean acknowledgedUnreported,
        boolean acknowledgedUnpaid,
        String unreportedSummary,
        String unpaidSummary,
        BigDecimal totalUnpaid
) {
}
