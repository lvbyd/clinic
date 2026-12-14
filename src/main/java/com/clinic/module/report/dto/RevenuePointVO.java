package com.clinic.module.report.dto;

import java.math.BigDecimal;

public record RevenuePointVO(
        String label,
        BigDecimal value
) {
}
