package com.clinic.module.basic.dto;

import java.time.LocalDateTime;

public record EmployeeVO(
        Long id,
        String empNo,
        String name,
        Integer gender,
        String title,
        Integer empType,
        Long deptId,
        String deptName,
        String specialty,
        String phone,
        Long userId,
        Integer status,
        LocalDateTime createTime
) {
}
