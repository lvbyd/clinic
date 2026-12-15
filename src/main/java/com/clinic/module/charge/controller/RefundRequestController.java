package com.clinic.module.charge.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.clinic.common.Result;
import com.clinic.module.charge.dto.RefundRequestVO;
import com.clinic.module.charge.dto.ReviewRefundRequestDTO;
import com.clinic.module.charge.service.RefundRequestService;
import com.clinic.security.LoginUser;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/refund-request")
public class RefundRequestController {

    private final RefundRequestService service;

    public RefundRequestController(RefundRequestService service) {
        this.service = service;
    }

    @GetMapping("/page")
    @PreAuthorize("hasAuthority('charge:view')")
    public Result<IPage<RefundRequestVO>> page(@RequestParam(defaultValue = "1") long page,
                                               @RequestParam(defaultValue = "10") long size,
                                               @RequestParam(required = false) Integer status,
                                               @RequestParam(required = false) String keyword) {
        return Result.ok(service.page(page, size, status, keyword));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('charge:refund')")
    public Result<Void> approve(@PathVariable Long id,
                                @Valid @RequestBody(required = false) ReviewRefundRequestDTO dto,
                                @AuthenticationPrincipal LoginUser user) {
        service.approve(id, dto, user);
        return Result.ok();
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAuthority('charge:refund')")
    public Result<Void> reject(@PathVariable Long id,
                               @Valid @RequestBody(required = false) ReviewRefundRequestDTO dto,
                               @AuthenticationPrincipal LoginUser user) {
        service.reject(id, dto, user);
        return Result.ok();
    }
}
