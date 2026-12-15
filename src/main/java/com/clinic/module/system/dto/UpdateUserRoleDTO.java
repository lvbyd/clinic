package com.clinic.module.system.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateUserRoleDTO(@NotNull Long roleId) {
}
