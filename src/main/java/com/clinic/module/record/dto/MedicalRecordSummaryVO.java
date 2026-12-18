package com.clinic.module.record.dto;

import lombok.Data;

import java.time.LocalDate;

@Data
public class MedicalRecordSummaryVO {
    private Long id;
    private Long regId;
    private String regNo;
    private Long patientId;
    private String patientName;
    private LocalDate visitDate;
    private String diagnosis;
    private String chiefComplaint;
    private String departmentName;
    private String doctorName;
    private Integer recordStatus;
    private Integer visitStatus;
    private Boolean hasExamReport;
    private Boolean hasPrescription;
    private Boolean followUpScheduled;
}
