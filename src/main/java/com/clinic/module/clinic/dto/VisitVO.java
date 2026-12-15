package com.clinic.module.clinic.dto;

import java.util.List;
import com.clinic.module.record.dto.MedicalRecordVO;

public record VisitVO(
        QueueVO registration,
        List<PrescriptionVO> history,
        MedicalRecordVO medicalRecord,
        List<MedicalRecordVO> medicalHistory
) {
}
