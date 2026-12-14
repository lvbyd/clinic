package com.clinic.module.basic.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DepartmentDTO(
        @NotBlank(message = "科室编码不能为空") @Size(max = 32, message = "科室编码过长") String deptCode,
        @NotBlank(message = "科室名称不能为空") @Size(max = 64, message = "科室名称过长") String deptName,
        @Size(max = 64, message = "位置过长") String location,
        @Size(max = 20, message = "电话过长") String phone,
        Integer canReg,
        Integer sortNo,
        Integer status
) {
}
