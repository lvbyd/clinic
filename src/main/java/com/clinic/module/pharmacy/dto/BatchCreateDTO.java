package com.clinic.module.pharmacy.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record BatchCreateDTO(
        @NotNull(message = "请选择药品") Long medicineId,
        @NotBlank(message = "请填写批号") @Size(max = 32, message = "批号过长") String batchNo,
        LocalDate productionDate,
        @NotNull(message = "请选择有效期") LocalDate expireDate,
        @NotNull(message = "请填写入库数量") @Min(value = 1, message = "入库数量至少为 1")
        @Max(value = 99999, message = "入库数量不能超过 99999") Integer quantity,
        @Size(max = 255, message = "备注过长") String remark
) {
}
