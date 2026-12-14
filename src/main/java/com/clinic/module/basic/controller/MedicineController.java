package com.clinic.module.basic.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.clinic.common.Result;
import com.clinic.module.basic.dto.MedicineDTO;
import com.clinic.module.basic.dto.MedicineVO;
import com.clinic.module.basic.service.MedicineService;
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

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/basic/medicine")
public class MedicineController {

    private final MedicineService service;

    public MedicineController(MedicineService service) {
        this.service = service;
    }

    @GetMapping("/page")
    @PreAuthorize("hasAuthority('basic:view')")
    public Result<IPage<MedicineVO>> page(@RequestParam(defaultValue = "1") long page,
                                         @RequestParam(defaultValue = "10") long size,
                                         @RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) String type,
                                         @RequestParam(required = false) Integer status) {
        return Result.ok(service.page(page, size, keyword, type, status));
    }

    @GetMapping("/options")
    @PreAuthorize("hasAuthority('basic:view')")
    public Result<List<Map<String, Object>>> options() {
        return Result.ok(service.options());
    }

    @GetMapping("/types")
    @PreAuthorize("hasAuthority('basic:view')")
    public Result<List<String>> types() {
        return Result.ok(service.types());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('basic:view')")
    public Result<MedicineVO> get(@PathVariable Long id) {
        return Result.ok(service.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('basic:add')")
    public Result<Long> create(@Valid @RequestBody MedicineDTO dto) {
        return Result.ok(service.create(dto));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('basic:edit')")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody MedicineDTO dto) {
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
