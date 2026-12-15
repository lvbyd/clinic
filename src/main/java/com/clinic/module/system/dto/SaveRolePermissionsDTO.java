package com.clinic.module.system.dto;

import jakarta.validation.constraints.NotNull;
import java.util.List;

public record SaveRolePermissionsDTO(@NotNull List<Long> permissionIds) {
}
