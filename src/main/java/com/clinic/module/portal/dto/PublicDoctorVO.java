package com.clinic.module.portal.dto;

public record PublicDoctorVO(
        Long id,
        String empNo,
        String name,
        String title,
        Long deptId,
        String deptName,
        String specialty,
        String searchInitials
) {
}

