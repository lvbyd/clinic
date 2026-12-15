package com.clinic.module.clinic.dto;

import java.util.List;

public record ScheduleGroupVO(String timeSlot, List<SchedulePatientVO> patients) {
}
