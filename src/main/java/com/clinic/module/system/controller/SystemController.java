package com.clinic.module.system.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.clinic.common.Result;
import com.clinic.module.system.dto.SystemRoleVO;
import com.clinic.module.system.dto.SystemUserVO;
import com.clinic.module.system.dto.UpdateUserPasswordDTO;
import com.clinic.module.system.dto.UpdateUserStatusDTO;
import com.clinic.module.system.service.SystemManageService;
import com.clinic.security.LoginUser;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/system")
@PreAuthorize("hasAuthority('system:view')")
public class SystemController {

    private final SystemManageService service;

    public SystemController(SystemManageService service) {
        this.service = service;
    }

    @GetMapping("/user/page")
    public Result<IPage<SystemUserVO>> userPage(@RequestParam(defaultValue = "1") long page,
                                                @RequestParam(defaultValue = "10") long size,
                                                @RequestParam(required = false) String keyword,
                                                @RequestParam(required = false) Long roleId,
                                                @RequestParam(required = false) Integer status) {
        return Result.ok(service.userPage(page, size, keyword, roleId, status));
    }

    @GetMapping("/role/list")
    public Result<List<SystemRoleVO>> roles() {
        return Result.ok(service.roles());
    }

    @PutMapping("/user/{id}/password")
    @PreAuthorize("hasAuthority('system:edit')")
    public Result<Void> updatePassword(@PathVariable Long id,
                                       @Valid @RequestBody UpdateUserPasswordDTO dto,
                                       @AuthenticationPrincipal LoginUser operator) {
        service.updatePassword(id, dto, operator.getId());
        return Result.ok();
    }

    @PutMapping("/user/{id}/status")
    @PreAuthorize("hasAuthority('system:edit')")
    public Result<Void> updateStatus(@PathVariable Long id,
                                     @Valid @RequestBody UpdateUserStatusDTO dto,
                                     @AuthenticationPrincipal LoginUser operator) {
        service.updateStatus(id, dto, operator.getId());
        return Result.ok();
    }
}
