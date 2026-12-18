package com.clinic.module.clinic.dto;

public record CompleteVisitDTO(
        boolean confirmUnreported,
        boolean confirmUnpaid
) {
    public static CompleteVisitDTO none() {
        return new CompleteVisitDTO(false, false);
    }
}
