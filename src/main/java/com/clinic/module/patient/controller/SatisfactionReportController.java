package com.clinic.module.patient.controller;

import com.clinic.common.Result;
import com.clinic.module.patient.service.PatientExperienceService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/report")
public class SatisfactionReportController {
    private final PatientExperienceService service;

    public SatisfactionReportController(PatientExperienceService service) {
        this.service = service;
    }

    @GetMapping("/satisfaction")
    @PreAuthorize("hasAuthority('report:view')")
    public Result<List<Map<String, Object>>> satisfaction() {
        return Result.ok(service.satisfactionReport());
    }
}
