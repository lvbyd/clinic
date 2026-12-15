package com.clinic.module.charge.dto;

import jakarta.validation.constraints.Size;

public record ReviewRefundRequestDTO(
        @Size(max = 255, message = "审核意见不能超过 255 字") String remark
) {
}
