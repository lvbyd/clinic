package com.clinic.module.hospital.controller;

import com.clinic.common.Result;
import com.clinic.module.hospital.dto.HospitalPortalVO;
import com.clinic.module.hospital.service.HospitalContentService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/patient/hospital")
@PreAuthorize("hasAuthority('patient:self')")
public class PatientHospitalController {

    private final HospitalContentService service;

    public PatientHospitalController(HospitalContentService service) {
        this.service = service;
    }

    @GetMapping
    public Result<HospitalPortalVO> portal() {
        return Result.ok(service.portal());
    }
}
