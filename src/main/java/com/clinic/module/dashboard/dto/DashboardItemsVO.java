package com.clinic.module.dashboard.dto;

import java.util.List;

public record DashboardItemsVO(
        String key,
        String title,
        String description,
        List<String> filters,
        List<DashboardItemVO> items
) {
}
