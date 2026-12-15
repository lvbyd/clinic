package com.clinic.module.hospital.dto;

import java.time.LocalDateTime;

public record AnnouncementVO(
        Long id,
        String noticeCode,
        String title,
        String category,
        String summary,
        String content,
        Integer isTop,
        Integer publishStatus,
        LocalDateTime publishTime,
        LocalDateTime expireTime,
        LocalDateTime updateTime
) {
}
