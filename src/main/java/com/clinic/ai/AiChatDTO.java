package com.clinic.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AiChatDTO(
        Long conversationId,
        @NotBlank(message = "请输入要咨询的问题")
        @Size(max = 2000, message = "单条消息不能超过 2000 字")
        String message
) {
}
