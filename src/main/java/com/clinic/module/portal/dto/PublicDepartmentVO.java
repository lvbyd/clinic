package com.clinic.module.portal.dto;

public record PublicDepartmentVO(
        Long id,
        String name,
        String location,
        Integer doctorCount,
        String searchInitials
) {
}

