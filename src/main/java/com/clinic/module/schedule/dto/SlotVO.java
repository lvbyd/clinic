package com.clinic.module.schedule.dto;

import java.math.BigDecimal;

public record SlotVO(
        Long id,
        String timeSlot,
        Integer totalNum,
        Integer remainNum,
        BigDecimal regFee,
        Integer status
) {
}
