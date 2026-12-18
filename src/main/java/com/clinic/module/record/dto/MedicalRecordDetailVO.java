package com.clinic.module.record.dto;

import com.clinic.module.clinic.dto.PrescriptionVO;
import com.clinic.module.exam.dto.ExamOrderVO;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record MedicalRecordDetailVO(
        Long id,
        Long regId,
        String regNo,
        Long patientId,
        String patientName,
        Integer patientGender,
        Integer patientAge,
        String patientPhone,
        String allergyHistory,
        String allergySnapshot,
        Long doctorId,
        String doctorName,
        Long deptId,
        String departmentName,
        LocalDate visitDate,
        String timeSlot,
        Integer visitStatus,
        Integer recordStatus,
        String chiefComplaint,
        String presentIllness,
        String pastHistory,
        String physicalExam,
        BigDecimal temperature,
        Integer systolicBp,
        Integer diastolicBp,
        Integer pulse,
        Integer respiratoryRate,
        BigDecimal height,
        BigDecimal weight,
        String diagnosis,
        String diagnosisCode,
        String advice,
        LocalDateTime signedTime,
        LocalDateTime createTime,
        List<ExamOrderVO> exams,
        List<PrescriptionVO> prescriptions,
        boolean canArrangeFollowUp
) {
}
