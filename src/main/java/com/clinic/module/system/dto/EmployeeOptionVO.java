package com.clinic.module.system.dto;

public record EmployeeOptionVO(
        Long id,
        String empNo,
        String name,
        String deptName,
        String title,
        Integer empType,
        String phone
) {
}
