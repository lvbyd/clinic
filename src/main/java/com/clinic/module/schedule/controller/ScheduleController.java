package com.clinic.module.schedule.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.clinic.common.Result;
import com.clinic.module.schedule.dto.DoctorScheduleVO;
import com.clinic.module.schedule.dto.ScheduleBatchDTO;
import com.clinic.module.schedule.dto.ScheduleDTO;
import com.clinic.module.schedule.dto.ScheduleVO;
import com.clinic.module.schedule.service.ScheduleService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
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

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/schedule")
public class ScheduleController {

    private final ScheduleService service;

    public ScheduleController(ScheduleService service) {
        this.service = service;
    }

    @GetMapping("/page")
    @PreAuthorize("hasAuthority('schedule:view')")
    public Result<IPage<ScheduleVO>> page(@RequestParam(defaultValue = "1") long page,
                                          @RequestParam(defaultValue = "10") long size,
                                          @RequestParam(required = false)
                                          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate workDate,
                                          @RequestParam(required = false) Long deptId,
                                          @RequestParam(required = false) Long doctorId,
                                          @RequestParam(required = false) Integer status,
                                          @RequestParam(required = false) Boolean tight) {
        return Result.ok(service.page(page, size, workDate, deptId, doctorId, status, tight));
    }

    @GetMapping("/doctors")
    @PreAuthorize("hasAuthority('schedule:view')")
    public Result<List<Map<String, Object>>> doctors() {
        return Result.ok(service.doctors());
    }

    @GetMapping("/available")
    @PreAuthorize("hasAuthority('schedule:view')")
    public Result<List<DoctorScheduleVO>> available(@RequestParam Long deptId,
                                                    @RequestParam
                                                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.ok(service.available(deptId, date));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('schedule:view')")
    public Result<ScheduleVO> get(@PathVariable Long id) {
        return Result.ok(service.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('schedule:add')")
    public Result<Long> create(@Valid @RequestBody ScheduleDTO dto) {
        return Result.ok(service.create(dto));
    }

    @PostMapping("/batch")
    @PreAuthorize("hasAuthority('schedule:add')")
    public Result<Map<String, Object>> batchCreate(@Valid @RequestBody ScheduleBatchDTO dto) {
        return Result.ok(service.batchCreate(dto));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('schedule:edit')")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody ScheduleDTO dto) {
        service.update(id, dto);
        return Result.ok();
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasAuthority('schedule:edit')")
    public Result<Void> changeStatus(@PathVariable Long id, @RequestParam Integer status) {
        service.changeStatus(id, status);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('schedule:delete')")
    public Result<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return Result.ok();
    }
}
