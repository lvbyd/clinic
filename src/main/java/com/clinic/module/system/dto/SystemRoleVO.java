package com.clinic.module.system.dto;

import java.util.List;

public record SystemRoleVO(
        Long id,
        String roleCode,
        String roleName,
        String remark,
        long userCount,
        List<String> permissions
) {
}
