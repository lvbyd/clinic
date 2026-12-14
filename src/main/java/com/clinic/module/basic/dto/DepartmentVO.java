package com.clinic.module.basic.dto;

import java.time.LocalDateTime;

public record DepartmentVO(
        Long id,
        String deptCode,
        String deptName,
        String location,
        String phone,
        Integer canReg,
        Integer sortNo,
        Integer status,
        LocalDateTime createTime
) {
}
