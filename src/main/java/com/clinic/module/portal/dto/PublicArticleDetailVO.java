package com.clinic.module.portal.dto;

import java.time.LocalDateTime;

public record PublicArticleDetailVO(
        Long id,
        String title,
        String summary,
        String content,
        String category,
        String cover,
        LocalDateTime publishTime
) {
}

