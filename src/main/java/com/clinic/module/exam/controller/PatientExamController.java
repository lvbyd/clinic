package com.clinic.module.exam.controller;

import com.clinic.common.Result;
import com.clinic.module.exam.dto.ExamOrderVO;
import com.clinic.module.exam.service.ExamService;
import com.clinic.security.LoginUser;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/patient/exam-orders")
@PreAuthorize("hasAuthority('patient:self')")
public class PatientExamController {
    private final ExamService service;
    public PatientExamController(ExamService service) { this.service = service; }
    @GetMapping("/mine")
    public Result<List<ExamOrderVO>> mine(@AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.myOrders(user));
    }
    @PostMapping("/{id}/pay")
    public Result<Void> pay(@PathVariable Long id, @RequestParam Integer payType,
                            @AuthenticationPrincipal LoginUser user) {
        service.paySelf(id, payType, user);
        return Result.ok();
    }
}
