package com.clinic.module.audit.dto;

import java.time.LocalDateTime;

public record AuditLogVO(
        Long id,
        String moduleCode,
        String actionCode,
        String bizType,
        Long bizId,
        String bizNo,
        Long operatorId,
        String operatorName,
        String summary,
        String beforeData,
        String afterData,
        LocalDateTime createTime
) {
}
