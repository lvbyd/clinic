package com.clinic.module.system.dto;

public record CreateUserVO(
        Long id,
        String username,
        String realName,
        String phone,
        Long roleId,
        String roleCode,
        String roleName,
        Long employeeId,
        String employeeName,
        String employeeDeptName,
        boolean mustChangePassword,
        String loginHint
) {
}
