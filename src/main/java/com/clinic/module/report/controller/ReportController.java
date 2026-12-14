package com.clinic.module.report.controller;

import com.clinic.common.Result;
import com.clinic.module.report.dto.ChartPointVO;
import com.clinic.module.report.dto.OverviewVO;
import com.clinic.module.report.dto.RevenuePointVO;
import com.clinic.module.report.service.ReportService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/report")
public class ReportController {

    private final ReportService service;

    public ReportController(ReportService service) {
        this.service = service;
    }

    @GetMapping("/overview")
    @PreAuthorize("hasAuthority('report:view')")
    public Result<OverviewVO> overview() {
        return Result.ok(service.overview());
    }

    @GetMapping("/visits/trend")
    @PreAuthorize("hasAuthority('report:view')")
    public Result<List<ChartPointVO>> visitTrend(@RequestParam(defaultValue = "7") int days) {
        return Result.ok(service.visitTrend(days));
    }

    @GetMapping("/revenue")
    @PreAuthorize("hasAuthority('report:view')")
    public Result<List<RevenuePointVO>> revenueTrend(@RequestParam(defaultValue = "7") int days) {
        return Result.ok(service.revenueTrend(days));
    }

    @GetMapping("/dept")
    @PreAuthorize("hasAuthority('report:view')")
    public Result<List<ChartPointVO>> deptDistribution(@RequestParam(defaultValue = "30") int days) {
        return Result.ok(service.deptDistribution(days));
    }

    @GetMapping("/medicine-top")
    @PreAuthorize("hasAuthority('report:view')")
    public Result<List<ChartPointVO>> medicineTop(@RequestParam(defaultValue = "30") int days,
                                                  @RequestParam(defaultValue = "10") int limit) {
        return Result.ok(service.medicineTop(days, limit));
    }

    @GetMapping("/slot-heat")
    @PreAuthorize("hasAuthority('report:view')")
    public Result<List<ChartPointVO>> slotHeat(@RequestParam(defaultValue = "7") int days) {
        return Result.ok(service.slotHeat(days));
    }
}
