package com.clinic.module.record.dto;
import java.math.BigDecimal;
import java.time.LocalDateTime;
public record MedicalRecordVO(
        Long id, Long regId, Long patientId, Long doctorId, String chiefComplaint,
        String presentIllness, String pastHistory, String allergySnapshot, String physicalExam,
        BigDecimal temperature, Integer systolicBp, Integer diastolicBp, Integer pulse,
        Integer respiratoryRate, BigDecimal height, BigDecimal weight, String diagnosis,
        String diagnosisCode, String advice, Integer status, LocalDateTime signedTime,
        LocalDateTime createTime
) {}
