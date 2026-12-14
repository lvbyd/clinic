package com.clinic.module.basic.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record EmployeeDTO(
        @NotBlank(message = "工号不能为空") @Size(max = 32, message = "工号过长") String empNo,
        @NotBlank(message = "姓名不能为空") @Size(max = 64, message = "姓名过长") String name,
        Integer gender,
        @Size(max = 32, message = "职称过长") String title,
        @NotNull(message = "人员类型不能为空") Integer empType,
        Long deptId,
        @Size(max = 128, message = "专长过长") String specialty,
        @Size(max = 20, message = "电话过长") String phone,
        Long userId,
        Integer status
) {
}
