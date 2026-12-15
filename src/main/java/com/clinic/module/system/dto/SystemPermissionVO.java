package com.clinic.module.system.dto;

public record SystemPermissionVO(
        Long id, String permCode, String permName, Integer permType,
        Long parentId, String path, String icon, Integer sortNo
) {
}
