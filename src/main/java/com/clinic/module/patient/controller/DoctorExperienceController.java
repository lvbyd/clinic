package com.clinic.module.patient.controller;

import com.clinic.common.Result;
import com.clinic.module.patient.service.PatientExperienceService;
import com.clinic.security.LoginUser;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/doctor")
public class DoctorExperienceController {
    private final PatientExperienceService service;

    public DoctorExperienceController(PatientExperienceService service) {
        this.service = service;
    }

    @GetMapping("/queue")
    @PreAuthorize("hasAuthority('clinic:view')")
    public Result<List<Map<String, Object>>> queue(@AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.doctorQueue(null, user));
    }

    @PostMapping("/queue/next")
    @PreAuthorize("hasAuthority('clinic:prescribe')")
    public Result<Long> next(@AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.callNext(null, user));
    }

    @GetMapping("/evaluations")
    @PreAuthorize("hasAuthority('clinic:view')")
    public Result<Map<String, Object>> evaluations(@AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.doctorEvaluations(user));
    }

    @GetMapping("/consultations")
    @PreAuthorize("hasAuthority('clinic:view')")
    public Result<List<Map<String, Object>>> consultations(@AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.doctorConsultations(user));
    }

    @GetMapping("/consultations/{id}/messages")
    @PreAuthorize("hasAuthority('clinic:view')")
    public Result<Map<String, Object>> messages(@PathVariable Long id,
                                                 @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.consultationMessages(id, user, true));
    }

    @PostMapping("/consultations/{id}/reply")
    @PreAuthorize("hasAuthority('clinic:prescribe')")
    public Result<Void> reply(@PathVariable Long id, @RequestBody Map<String, Object> dto,
                              @AuthenticationPrincipal LoginUser user) {
        service.doctorReply(id, dto, user);
        return Result.ok();
    }

    @PostMapping("/consultations/{id}/prescribe")
    @PreAuthorize("hasAuthority('clinic:prescribe')")
    public Result<Void> prescribe(@PathVariable Long id, @RequestBody Map<String, Object> dto,
                                  @AuthenticationPrincipal LoginUser user) {
        service.prescribe(id, dto, user);
        return Result.ok();
    }
}
