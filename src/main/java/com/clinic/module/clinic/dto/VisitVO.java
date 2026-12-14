package com.clinic.module.clinic.dto;

import java.util.List;

public record VisitVO(
        QueueVO registration,
        List<PrescriptionVO> history
) {
}
