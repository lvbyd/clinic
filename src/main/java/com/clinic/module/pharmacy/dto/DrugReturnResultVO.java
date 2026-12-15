package com.clinic.module.pharmacy.dto;

import java.util.List;

public record DrugReturnResultVO(
        Long presId,
        String presNo,
        int itemCount,
        int totalQuantity,
        List<String> batchDetails
) {
}
