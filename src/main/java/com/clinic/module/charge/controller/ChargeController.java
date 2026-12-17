package com.clinic.module.charge.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.clinic.common.Result;
import com.clinic.module.charge.dto.ChargeVO;
import com.clinic.module.charge.dto.CollectDTO;
import com.clinic.module.charge.dto.PendingChargeVO;
import com.clinic.module.charge.dto.RegistrationChargeVO;
import com.clinic.module.charge.service.ChargeService;
import com.clinic.security.LoginUser;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Map;
import java.util.List;

@RestController
@RequestMapping("/api/charge")
public class ChargeController {

    private final ChargeService service;

    public ChargeController(ChargeService service) {
        this.service = service;
    }

    @GetMapping("/pending/page")
    @PreAuthorize("hasAuthority('charge:view')")
    public Result<IPage<PendingChargeVO>> pending(@RequestParam(defaultValue = "1") long page,
                                                  @RequestParam(defaultValue = "10") long size,
                                                  @RequestParam(required = false) String keyword) {
        return Result.ok(service.pending(page, size, keyword));
    }

    @GetMapping("/pending-registrations")
    @PreAuthorize("hasAuthority('charge:view')")
    public Result<List<RegistrationChargeVO>> pendingRegistrations(
            @RequestParam(required = false) String keyword) {
        return Result.ok(service.pendingRegistrationCharges(keyword, null));
    }

    @PostMapping("/registration-charges/{id}/pay")
    @PreAuthorize("hasAuthority('charge:add')")
    public Result<Long> payRegistration(@PathVariable Long id,
                                        @RequestParam Integer payType,
                                        @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.collectRegistration(id, payType, user, 1));
    }

    @PostMapping("/collect")
    @PreAuthorize("hasAuthority('charge:add')")
    public Result<Long> collect(@Valid @RequestBody CollectDTO dto,
                                @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.collect(dto, user));
    }

    @GetMapping("/page")
    @PreAuthorize("hasAuthority('charge:view')")
    public Result<IPage<ChargeVO>> page(@RequestParam(defaultValue = "1") long page,
                                        @RequestParam(defaultValue = "10") long size,
                                        @RequestParam(required = false) String keyword,
                                        @RequestParam(required = false) Integer payStatus,
                                        @RequestParam(required = false)
                                        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.ok(service.page(page, size, keyword, payStatus, date));
    }

    @PostMapping("/{id}/refund")
    @PreAuthorize("hasAuthority('charge:refund')")
    public Result<Void> refund(@PathVariable Long id,
                               @RequestParam(required = false) String reason,
                               @AuthenticationPrincipal LoginUser user) {
        service.refund(id, reason, user);
        return Result.ok();
    }

    @GetMapping("/today")
    @PreAuthorize("hasAuthority('charge:view')")
    public Result<Map<String, Object>> today() {
        return Result.ok(service.today());
    }
}
