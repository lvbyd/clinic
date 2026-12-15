package com.clinic.module.record.controller;

import com.clinic.common.Result;
import com.clinic.module.record.dto.MedicalRecordDTO;
import com.clinic.module.record.dto.MedicalRecordVO;
import com.clinic.module.record.service.MedicalRecordService;
import com.clinic.security.LoginUser;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/record")
public class MedicalRecordController {
    private final MedicalRecordService service;
    public MedicalRecordController(MedicalRecordService service) { this.service = service; }
    @GetMapping("/{regId}") @PreAuthorize("hasAuthority('record:view')")
    public Result<MedicalRecordVO> current(@PathVariable Long regId, @AuthenticationPrincipal LoginUser user) { return Result.ok(service.current(regId, user)); }
    @PutMapping("/draft") @PreAuthorize("hasAuthority('record:edit')")
    public Result<MedicalRecordVO> draft(@Valid @RequestBody MedicalRecordDTO dto, @AuthenticationPrincipal LoginUser user) { return Result.ok(service.saveDraft(dto, user)); }
    @PostMapping("/{regId}/complete") @PreAuthorize("hasAuthority('record:edit')")
    public Result<Void> complete(@PathVariable Long regId, @AuthenticationPrincipal LoginUser user) { service.complete(regId, user); return Result.ok(); }
    @GetMapping("/patient/{patientId}") @PreAuthorize("hasAuthority('patient:self')")
    public Result<List<MedicalRecordVO>> patient(@PathVariable Long patientId, @AuthenticationPrincipal LoginUser user) { return Result.ok(service.recentForPatient(patientId, user)); }
}
