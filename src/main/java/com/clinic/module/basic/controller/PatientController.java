package com.clinic.module.basic.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.clinic.common.Result;
import com.clinic.module.basic.dto.PatientDTO;
import com.clinic.module.basic.dto.PatientVO;
import com.clinic.module.basic.service.PatientService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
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
@RequestMapping("/api/basic/patient")
public class PatientController {

    private final PatientService service;

    public PatientController(PatientService service) {
        this.service = service;
    }

    @GetMapping("/page")
    @PreAuthorize("hasAuthority('basic:view')")
    public Result<IPage<PatientVO>> page(@RequestParam(defaultValue = "1") long page,
                                        @RequestParam(defaultValue = "10") long size,
                                        @RequestParam(required = false) String keyword) {
        return Result.ok(service.page(page, size, keyword));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('basic:view')")
    public Result<PatientVO> get(@PathVariable Long id) {
        return Result.ok(service.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('basic:add')")
    public Result<Long> create(@Valid @RequestBody PatientDTO dto) {
        return Result.ok(service.create(dto));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('basic:edit')")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody PatientDTO dto) {
        service.update(id, dto);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('basic:delete')")
    public Result<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return Result.ok();
    }
}
