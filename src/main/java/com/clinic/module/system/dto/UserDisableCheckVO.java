package com.clinic.module.system.dto;

import java.time.LocalDateTime;
import java.util.List;

public record UserDisableCheckVO(
        boolean doctor,
        long pendingRegistrationCount,
        List<PendingRegistrationVO> pendingRegistrations
) {
    public record PendingRegistrationVO(
            Long id,
            String regNo,
            String patientName,
            LocalDateTime regTime
    ) {
    }
}
