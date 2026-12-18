package com.clinic.module.dashboard.dto;

import com.clinic.module.report.dto.ChartPointVO;

import java.util.List;

public record DashboardCardVO(
        String key,
        String title,
        String value,
        String unit,
        String subtitle,
        String tone,
        String path,
        boolean empty,
        List<DashboardBreakdownVO> breakdown,
        List<ChartPointVO> trend,
        List<String> filters
) {
}
