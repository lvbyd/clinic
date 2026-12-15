package com.clinic.module.hospital.dto;

import java.util.List;

public record HospitalPortalVO(
        HospitalInfoDTO info,
        List<AnnouncementVO> announcements
) {
}
