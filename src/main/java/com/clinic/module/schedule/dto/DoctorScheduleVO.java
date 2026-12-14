package com.clinic.module.schedule.dto;

import java.util.List;

public record DoctorScheduleVO(
        Long doctorId,
        String doctorName,
        String title,
        String specialty,
        Long deptId,
        String deptName,
        List<SlotVO> slots
) {
}
