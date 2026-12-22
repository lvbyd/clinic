package com.clinic.module.patient.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.clinic.common.Result;
import com.clinic.module.patient.dto.PatientChargeVO;
import com.clinic.module.charge.dto.CreateRefundRequestDTO;
import com.clinic.module.patient.dto.BindExistingProfileDTO;
import com.clinic.module.patient.dto.ChangePasswordDTO;
import com.clinic.module.patient.dto.PatientPrescriptionVO;
import com.clinic.module.patient.dto.PatientProfileDTO;
import com.clinic.module.patient.dto.PatientProfileVO;
import com.clinic.module.patient.dto.PatientRegistrationVO;
import com.clinic.module.patient.dto.PortalPayDTO;
import com.clinic.module.patient.dto.PortalSummaryVO;
import com.clinic.module.charge.dto.RegistrationChargeVO;
import com.clinic.module.charge.dto.UnifiedPendingChargeVO;
import com.clinic.module.patient.service.PatientPortalService;
import com.clinic.module.registration.dto.DeptOptionVO;
import com.clinic.module.registration.dto.RegistrationVO;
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

@RestController
@RequestMapping("/api/patient")
@PreAuthorize("hasAuthority('patient:self')")
public class PatientPortalController {

    private final PatientPortalService service;

    public PatientPortalController(PatientPortalService service) {
        this.service = service;
    }

    @GetMapping("/profile")
    public Result<PatientProfileVO> profile(@AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.profile(user));
    }

    @PutMapping("/profile")
    public Result<Void> updateProfile(@Valid @RequestBody PatientProfileDTO dto,
                                      @AuthenticationPrincipal LoginUser user) {
        service.updateProfile(dto, user);
        return Result.ok();
    }

    @PutMapping("/password")
    public Result<Void> changePassword(@Valid @RequestBody ChangePasswordDTO dto,
                                       @AuthenticationPrincipal LoginUser user) {
        service.changePassword(dto, user);
        return Result.ok();
    }

    @PutMapping("/profile/rebind")
    public Result<Void> bindExistingProfile(@Valid @RequestBody BindExistingProfileDTO dto,
                                            @AuthenticationPrincipal LoginUser user) {
        service.bindExistingProfile(dto, user);
        return Result.ok();
    }

    @GetMapping("/summary")
    public Result<PortalSummaryVO> summary(@AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.summary(user));
    }

    @GetMapping("/departments")
    public Result<List<DeptOptionVO>> departments() {
        return Result.ok(service.departments());
    }

    @GetMapping("/schedules")
    public Result<List<DoctorScheduleVO>> schedules(@RequestParam Long deptId,
                                                    @RequestParam(required = false)
                                                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.ok(service.schedules(deptId, date));
    }

    @PostMapping("/registrations")
    public Result<RegistrationVO> register(@RequestParam Long scheduleId,
                                           @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.createRegistration(scheduleId, user));
    }

    @GetMapping("/registrations")
    public Result<IPage<PatientRegistrationVO>> registrations(@RequestParam(defaultValue = "1") long page,
                                                              @RequestParam(defaultValue = "10") long size,
                                                              @RequestParam(required = false) Integer visitStatus,
                                                              @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.registrations(page, size, visitStatus, user));
    }

    @PutMapping("/registrations/{id}/cancel")
    public Result<Void> cancel(@PathVariable Long id,
                               @RequestParam(required = false) String reason,
                               @AuthenticationPrincipal LoginUser user) {
        service.cancel(id, reason, user);
        return Result.ok();
    }

    @PostMapping("/registrations/{id}/reschedule")
    public Result<PatientRegistrationVO> reschedule(@PathVariable Long id,
                                                    @RequestParam Long scheduleId,
                                                    @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.reschedule(id, scheduleId, user));
    }

    @GetMapping("/prescriptions")
    public Result<IPage<PatientPrescriptionVO>> prescriptions(@RequestParam(defaultValue = "1") long page,
                                                              @RequestParam(defaultValue = "10") long size,
                                                              @RequestParam(required = false) Integer status,
                                                              @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.prescriptions(page, size, status, user));
    }

    @GetMapping("/pending-charges")
    public Result<List<PatientPrescriptionVO>> pendingCharges(
            @RequestParam(required = false) String sort,
            @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.pendingCharges(user, sort));
    }

    @GetMapping({"/pending-charges/unified", "/pending/unified"})
    public Result<IPage<UnifiedPendingChargeVO>> pendingUnified(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "200") long size,
            @RequestParam(required = false) String sort,
            @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.pendingUnified(user, page, size, sort));
    }

    @GetMapping("/registration-charges")
    public Result<List<RegistrationChargeVO>> pendingRegistrationCharges(
            @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.pendingRegistrationCharges(user));
    }

    @PostMapping("/registration-charges/{id}/pay")
    public Result<Long> payRegistrationCharge(@PathVariable Long id,
                                              @RequestParam Integer payType,
                                              @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.payRegistrationCharge(id, payType, user));
    }

    @PostMapping("/pay")
    public Result<Long> pay(@Valid @RequestBody PortalPayDTO dto,
                            @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.pay(dto, user));
    }

    @PostMapping("/refund-requests")
    public Result<Long> createRefundRequest(@Valid @RequestBody CreateRefundRequestDTO dto,
                                            @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.createRefundRequest(dto, user));
    }

    @GetMapping("/charges")
    public Result<IPage<PatientChargeVO>> charges(@RequestParam(defaultValue = "1") long page,
                                                  @RequestParam(defaultValue = "10") long size,
                                                  @RequestParam(required = false) String sort,
                                                  @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.charges(page, size, user, sort));
    }
}
