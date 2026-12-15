package com.clinic.module.hospital.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.clinic.common.Result;
import com.clinic.module.hospital.dto.AnnouncementDTO;
import com.clinic.module.hospital.dto.AnnouncementVO;
import com.clinic.module.hospital.dto.HospitalInfoDTO;
import com.clinic.module.hospital.service.HospitalContentService;
import com.clinic.security.LoginUser;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/hospital")
public class HospitalAdminController {

    private final HospitalContentService service;

    public HospitalAdminController(HospitalContentService service) {
        this.service = service;
    }

    @GetMapping("/info")
    @PreAuthorize("hasAuthority('hospital:view')")
    public Result<HospitalInfoDTO> info() {
        return Result.ok(service.info());
    }

    @PutMapping("/info")
    @PreAuthorize("hasAuthority('hospital:edit')")
    public Result<Void> updateInfo(@Valid @RequestBody HospitalInfoDTO dto) {
        service.updateInfo(dto);
        return Result.ok();
    }

    @GetMapping("/announcements/page")
    @PreAuthorize("hasAuthority('hospital:view')")
    public Result<IPage<AnnouncementVO>> page(@RequestParam(defaultValue = "1") long page,
                                              @RequestParam(defaultValue = "10") long size,
                                              @RequestParam(required = false) Integer publishStatus,
                                              @RequestParam(required = false) String keyword) {
        return Result.ok(service.page(page, size, publishStatus, keyword));
    }

    @PostMapping("/announcements")
    @PreAuthorize("hasAuthority('hospital:edit')")
    public Result<Long> create(@Valid @RequestBody AnnouncementDTO dto,
                               @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.createAnnouncement(dto, user == null ? null : user.getUsername()));
    }

    @PutMapping("/announcements/{id}")
    @PreAuthorize("hasAuthority('hospital:edit')")
    public Result<Void> update(@PathVariable Long id,
                               @Valid @RequestBody AnnouncementDTO dto) {
        service.updateAnnouncement(id, dto);
        return Result.ok();
    }

    @DeleteMapping("/announcements/{id}")
    @PreAuthorize("hasAuthority('hospital:edit')")
    public Result<Void> delete(@PathVariable Long id) {
        service.deleteAnnouncement(id);
        return Result.ok();
    }
}
