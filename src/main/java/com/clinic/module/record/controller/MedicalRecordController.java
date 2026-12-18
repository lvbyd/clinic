package com.clinic.module.record.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.clinic.common.Result;
import com.clinic.module.clinic.dto.CompletionCheckVO;
import com.clinic.module.clinic.dto.CompleteVisitDTO;
import com.clinic.module.clinic.dto.VisitCompletionVO;
import com.clinic.module.record.dto.MedicalRecordDTO;
import com.clinic.module.record.dto.MedicalRecordDetailVO;
import com.clinic.module.record.dto.MedicalRecordSummaryVO;
import com.clinic.module.record.dto.MedicalRecordVO;
import com.clinic.module.record.service.MedicalRecordArchiveService;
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
    private final MedicalRecordArchiveService archiveService;
    public MedicalRecordController(MedicalRecordService service,
                                   MedicalRecordArchiveService archiveService) {
        this.service = service;
        this.archiveService = archiveService;
    }
    @GetMapping("/archive/page")
    @PreAuthorize("hasAnyAuthority('record:view','patient:self')")
    public Result<IPage<MedicalRecordSummaryVO>> archivePage(
            @RequestParam(required = false) Long patientId,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "9") long size,
            @AuthenticationPrincipal LoginUser user) {
        return Result.ok(archiveService.page(user, patientId, year, keyword, page, size));
    }
    @GetMapping("/archive/{recordId}")
    @PreAuthorize("hasAnyAuthority('record:view','patient:self')")
    public Result<MedicalRecordDetailVO> archiveDetail(@PathVariable Long recordId,
                                                       @AuthenticationPrincipal LoginUser user) {
        return Result.ok(archiveService.detail(recordId, user));
    }
    @GetMapping("/{regId}") @PreAuthorize("hasAuthority('record:view')")
    public Result<MedicalRecordVO> current(@PathVariable Long regId, @AuthenticationPrincipal LoginUser user) { return Result.ok(service.current(regId, user)); }
    @GetMapping("/{regId}/completion-check") @PreAuthorize("hasAuthority('record:edit')")
    public Result<CompletionCheckVO> completionCheck(@PathVariable Long regId, @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.completionCheck(regId, user));
    }
    @PutMapping("/draft") @PreAuthorize("hasAuthority('record:edit')")
    public Result<MedicalRecordVO> draft(@Valid @RequestBody MedicalRecordDTO dto, @AuthenticationPrincipal LoginUser user) { return Result.ok(service.saveDraft(dto, user)); }
    @PostMapping("/{regId}/complete") @PreAuthorize("hasAuthority('record:edit')")
    public Result<VisitCompletionVO> complete(@PathVariable Long regId,
                                               @RequestBody(required = false) CompleteVisitDTO dto,
                                               @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.complete(regId, dto == null ? CompleteVisitDTO.none() : dto, user));
    }
    @GetMapping("/patient/{patientId}") @PreAuthorize("hasAuthority('patient:self')")
    public Result<List<MedicalRecordVO>> patient(@PathVariable Long patientId, @AuthenticationPrincipal LoginUser user) { return Result.ok(service.recentForPatient(patientId, user)); }
}
