package com.clinic.module.clinic.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record SchedulePatientVO(
        Long regId, String regNo, Long patientId, String patientName, Integer gender, Integer age,
        String allergyHistory, Integer source, Integer visitStatus, String timeSlot,
        String deptName, BigDecimal regFee, boolean regFeePaid,
        long historyCount, String lastDiagnosis, LocalDateTime regTime,
        boolean canManage
) {
}
