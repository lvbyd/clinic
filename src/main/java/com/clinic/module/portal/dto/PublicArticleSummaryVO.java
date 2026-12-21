package com.clinic.module.portal.dto;

import java.time.LocalDateTime;

public record PublicArticleSummaryVO(
        Long id,
        String title,
        String summary,
        String category,
        String cover,
        LocalDateTime publishTime,
        Integer isTop
) {
}

