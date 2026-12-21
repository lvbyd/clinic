package com.clinic.module.system.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.clinic.common.Result;
import com.clinic.module.system.dto.CreateUserDTO;
import com.clinic.module.system.dto.CreateUserVO;
import com.clinic.module.system.dto.EmployeeOptionVO;
import com.clinic.module.system.dto.SystemRoleVO;
import com.clinic.module.system.dto.SystemUserVO;
import com.clinic.module.system.dto.UpdateUserPasswordDTO;
import com.clinic.module.system.dto.UpdateUserStatusDTO;
import com.clinic.module.system.dto.SystemPermissionVO;
import com.clinic.module.system.dto.SaveRolePermissionsDTO;
import com.clinic.module.system.dto.UpdateUserRoleDTO;
import com.clinic.module.system.dto.UserDisableCheckVO;
import com.clinic.module.system.dto.UsernameSuggestionVO;
import com.clinic.module.system.service.SystemManageService;
import com.clinic.security.LoginUser;
import jakarta.validation.Valid;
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

    @PostMapping("/user")
    @PreAuthorize("hasAuthority('system:user:add')")
    public Result<CreateUserVO> createUser(@Valid @RequestBody CreateUserDTO dto,
                                           @AuthenticationPrincipal LoginUser operator) {
        return Result.ok(service.createUser(dto, operator.getId()));
    }

    @GetMapping("/employee/options")
    public Result<List<EmployeeOptionVO>> employeeOptions(@RequestParam String roleCode) {
        return Result.ok(service.employeeOptions(roleCode));
    }

    @GetMapping("/user/suggest-username")
    public Result<UsernameSuggestionVO> suggestUsername(@RequestParam String roleCode) {
        return Result.ok(service.suggestUsername(roleCode));
    }

    @GetMapping("/user/{id}/disable-check")
    public Result<UserDisableCheckVO> disableCheck(@PathVariable Long id) {
        return Result.ok(service.disableCheck(id));
    }

    @GetMapping("/role/list")
    public Result<List<SystemRoleVO>> roles() {
        return Result.ok(service.roles());
    }

    @GetMapping("/permission/list")
    public Result<List<SystemPermissionVO>> permissions() {
        return Result.ok(service.permissions());
    }

    @GetMapping("/role/{id}/permissions")
    public Result<List<Long>> rolePermissions(@PathVariable Long id) {
        return Result.ok(service.rolePermissionIds(id));
    }

    @PutMapping("/role/{id}/permissions")
    @PreAuthorize("hasAuthority('system:edit')")
    public Result<Void> saveRolePermissions(@PathVariable Long id,
                                            @Valid @RequestBody SaveRolePermissionsDTO dto,
                                            @AuthenticationPrincipal LoginUser operator) {
        service.saveRolePermissions(id, dto, operator.getId());
        return Result.ok();
    }

    @PutMapping("/user/{id}/role")
    @PreAuthorize("hasAuthority('system:edit')")
    public Result<Void> updateUserRole(@PathVariable Long id,
                                       @Valid @RequestBody UpdateUserRoleDTO dto,
                                       @AuthenticationPrincipal LoginUser operator) {
        service.updateUserRole(id, dto, operator.getId());
        return Result.ok();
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
