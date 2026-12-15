package com.clinic.module.charge.dto;

import java.time.LocalDateTime;

public record RefundRequestBriefVO(
        Long id,
        Integer status,
        String reason,
        String reviewRemark,
        LocalDateTime applyTime,
        LocalDateTime reviewTime,
        String reviewerName
) {
}
