package com.clinic.module.auth.dto;

import java.util.List;

public record UserVO(
        Long id,
        String username,
        String realName,
        String roleCode,
        String roleName,
        List<MenuVO> menus,
        List<String> permissions,
        boolean mustChangePassword
) {
}
