package com.clinic.module.report.dto;

import java.math.BigDecimal;

public record OverviewVO(
        long todayVisits,
        long todayCharges,
        BigDecimal todayRevenue,
        long pendingCharge,
        long pendingDispense
) {
}
