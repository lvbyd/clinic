package com.clinic.module.system.dto;

import java.time.LocalDateTime;

public record SystemUserVO(
        Long id,
        String username,
        String realName,
        String phone,
        Long roleId,
        String roleCode,
        String roleName,
        Integer status,
        LocalDateTime createTime,
        LocalDateTime updateTime
) {
}
