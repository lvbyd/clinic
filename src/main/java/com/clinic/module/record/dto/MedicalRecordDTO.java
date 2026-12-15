package com.clinic.module.record.dto;
import java.math.BigDecimal;
public record MedicalRecordDTO(
        Long regId, String chiefComplaint, String presentIllness, String pastHistory,
        String allergySnapshot, String physicalExam, BigDecimal temperature,
        Integer systolicBp, Integer diastolicBp, Integer pulse, Integer respiratoryRate,
        BigDecimal height, BigDecimal weight, String diagnosis, String diagnosisCode, String advice
) {}
