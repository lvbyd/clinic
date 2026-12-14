package com.clinic.module.clinic.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record PrescriptionDTO(
        @NotNull(message = "请选择挂号记录") Long regId,
        @NotBlank(message = "请填写诊断") @Size(max = 255, message = "诊断过长") String diagnosis,
        @Size(max = 500, message = "医嘱过长") String advice,
        @NotNull(message = "请添加处方药品") List<@Valid PrescriptionItemDTO> items
) {

    public record PrescriptionItemDTO(
            @NotNull(message = "请选择药品") Long medicineId,
            @NotNull(message = "数量不能为空") @Min(value = 1, message = "数量至少为 1")
            @Max(value = 999, message = "数量不能超过 999") Integer quantity,
            @Size(max = 64, message = "用法用量过长") String dosage,
            @Size(max = 32, message = "频次过长") String frequency,
            @Min(value = 1, message = "天数至少为 1") @Max(value = 90, message = "天数不能超过 90") Integer days
    ) {
    }
}
