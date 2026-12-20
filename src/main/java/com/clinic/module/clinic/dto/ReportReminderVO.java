package com.clinic.module.clinic.dto;

import java.time.LocalDateTime;

public record ReportReminderVO(
        Long regId,
        String regNo,
        Long recordId,
        Long patientId,
        String patientName,
        Long examOrderId,
        String examOrderNo,
        LocalDateTime reportedTime
) {
}
