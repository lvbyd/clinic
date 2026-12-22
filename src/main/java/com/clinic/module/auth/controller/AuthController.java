package com.clinic.module.auth.controller;

import com.clinic.common.Result;
import com.clinic.module.auth.dto.ChangePasswordDTO;
import com.clinic.module.auth.dto.LoginDTO;
import com.clinic.module.auth.dto.LoginVO;
import com.clinic.module.auth.dto.RegisterDTO;
import com.clinic.module.auth.dto.ResetPasswordDTO;
import com.clinic.module.auth.dto.UserVO;
import com.clinic.module.auth.service.AuthService;
import com.clinic.security.LoginUser;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public Result<LoginVO> login(@Valid @RequestBody LoginDTO dto) {
        return Result.ok(authService.login(dto));
    }

    @PostMapping("/register")
    public Result<LoginVO> register(@Valid @RequestBody RegisterDTO dto) {
        return Result.ok(authService.register(dto));
    }

    @PostMapping("/patient/reset-password")
    public Result<Void> resetPatientPassword(@Valid @RequestBody ResetPasswordDTO dto) {
        authService.resetPatientPassword(dto);
        return Result.ok();
    }

    @GetMapping("/me")
    public Result<UserVO> me(@AuthenticationPrincipal LoginUser loginUser) {
        return Result.ok(authService.current(loginUser.getId()));
    }

    @PostMapping("/logout")
    public Result<Void> logout() {
        return Result.ok();
    }

    @PutMapping("/password")
    public Result<Void> changeOwnPassword(@Valid @RequestBody ChangePasswordDTO dto,
                                          @AuthenticationPrincipal LoginUser loginUser) {
        authService.changeOwnPassword(loginUser.getId(), dto);
        return Result.ok();
    }
}
