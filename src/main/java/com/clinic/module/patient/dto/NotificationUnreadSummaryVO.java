package com.clinic.module.patient.dto;

public record NotificationUnreadSummaryVO(
        long total,
        long visitReminders,
        long payment,
        long report,
        long followUp,
        long system
) {
}
