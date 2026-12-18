package com.clinic.module.dashboard.controller;

import com.clinic.common.Result;
import com.clinic.module.dashboard.dto.DashboardCardVO;
import com.clinic.module.dashboard.dto.DashboardItemsVO;
import com.clinic.module.dashboard.service.DashboardService;
import com.clinic.security.LoginUser;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
@PreAuthorize("isAuthenticated()")
public class DashboardController {
    private final DashboardService service;

    public DashboardController(DashboardService service) {
        this.service = service;
    }

    @GetMapping("/cards/{key}")
    public Result<DashboardCardVO> card(@PathVariable String key,
                                        @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.card(user, key));
    }

    @GetMapping("/cards/{key}/items")
    public Result<DashboardItemsVO> items(@PathVariable String key,
                                          @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.items(user, key));
    }
}
