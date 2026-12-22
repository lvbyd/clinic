package com.clinic.module.basic.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record MedicineDTO(
        @NotBlank(message = "药品编码不能为空") @Size(max = 32, message = "药品编码过长") String medCode,
        @NotBlank(message = "药品名称不能为空") @Size(max = 64, message = "药品名称过长") String medName,
        @Size(max = 64, message = "通用名过长") String genericName,
        @Size(max = 64, message = "规格过长") String spec,
        @Size(max = 16, message = "单位过长") String unit,
        @Size(max = 32, message = "分类过长") String type,
        @Size(max = 128, message = "厂家名称过长") String manufacturer,
        Integer prescriptionType,
        @NotNull(message = "单价不能为空") @DecimalMin(value = "0", message = "单价不能为负") BigDecimal price,
        Integer warnStock,
        Integer status
) {
}
