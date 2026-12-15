package com.clinic.module.hospital.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public record AnnouncementDTO(
        @NotBlank(message = "请输入公告标题")
        @Size(max = 128, message = "公告标题过长") String title,
        @NotBlank(message = "请输入公告分类")
        @Size(max = 32, message = "公告分类过长") String category,
        @Size(max = 500, message = "公告摘要过长") String summary,
        @NotBlank(message = "请输入公告正文") String content,
        @NotNull(message = "请选择是否置顶")
        @Min(0) @Max(1) Integer isTop,
        @NotNull(message = "请选择发布状态")
        @Min(1) @Max(2) Integer publishStatus,
        LocalDateTime expireTime
) {
}
