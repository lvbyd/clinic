package com.clinic.module.registration.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.clinic.common.Result;
import com.clinic.module.basic.dto.PatientDTO;
import com.clinic.module.registration.dto.DeptOptionVO;
import com.clinic.module.registration.dto.PatientBriefVO;
import com.clinic.module.registration.dto.RegistrationDTO;
import com.clinic.module.registration.dto.RegistrationVO;
import com.clinic.module.registration.service.RegistrationService;
import com.clinic.module.patient.service.PatientExperienceService;
import com.clinic.module.schedule.dto.DoctorScheduleVO;
import com.clinic.security.LoginUser;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/registration")
public class RegistrationController {

    private final RegistrationService service;
    private final PatientExperienceService patientExperienceService;

    public RegistrationController(RegistrationService service,
                                  PatientExperienceService patientExperienceService) {
        this.service = service;
        this.patientExperienceService = patientExperienceService;
    }

    @GetMapping("/page")
    @PreAuthorize("hasAuthority('reg:view')")
    public Result<IPage<RegistrationVO>> page(@RequestParam(defaultValue = "1") long page,
                                              @RequestParam(defaultValue = "10") long size,
                                              @RequestParam(required = false) String keyword,
                                              @RequestParam(required = false) Integer visitStatus,
                                              @RequestParam(required = false) Boolean checkinPending,
                                              @RequestParam(required = false) Boolean cancelPending,
                                              @RequestParam(required = false)
                                              @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.ok(service.page(page, size, keyword, visitStatus, date,
                checkinPending, cancelPending));
    }

    @GetMapping("/patients")
    @PreAuthorize("hasAnyAuthority('reg:view','reg:add')")
    public Result<List<PatientBriefVO>> searchPatients(@RequestParam String keyword) {
        return Result.ok(service.searchPatients(keyword));
    }

    @PostMapping("/patients")
    @PreAuthorize("hasAuthority('reg:add')")
    public Result<Long> createPatient(@Valid @RequestBody PatientDTO dto) {
        return Result.ok(service.createPatient(dto));
    }

    @GetMapping("/departments")
    @PreAuthorize("hasAnyAuthority('reg:view','reg:add')")
    public Result<List<DeptOptionVO>> departments() {
        return Result.ok(service.departments());
    }

    @GetMapping("/schedules")
    @PreAuthorize("hasAnyAuthority('reg:view','reg:add')")
    public Result<List<DoctorScheduleVO>> schedules(@RequestParam Long deptId,
                                                    @RequestParam
                                                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.ok(service.available(deptId, date));
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('reg:view')")
    public Result<Map<String, Object>> summary(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.ok(service.summary(date));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('reg:view')")
    public Result<RegistrationVO> get(@PathVariable Long id) {
        return Result.ok(service.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('reg:add')")
    public Result<RegistrationVO> create(@Valid @RequestBody RegistrationDTO dto,
                                         @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.create(dto, user == null ? null : user.getId()));
    }

    @PutMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('reg:cancel')")
    public Result<Void> cancel(@PathVariable Long id,
                               @RequestParam(required = false) String reason,
                               @AuthenticationPrincipal LoginUser user) {
        service.cancel(id, reason, user == null ? null : user.getId());
        return Result.ok();
    }

    @PostMapping("/{id}/checkin")
    @PreAuthorize("hasAuthority('reg:add')")
    public Result<Map<String, Object>> checkin(@PathVariable Long id,
                                                @AuthenticationPrincipal LoginUser user) {
        return Result.ok(patientExperienceService.registrarCheckin(id, user));
    }
}
