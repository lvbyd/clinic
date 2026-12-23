package com.clinic.module.report.service;

import com.clinic.module.report.dto.ChartPointVO;
import com.clinic.module.report.dto.OverviewVO;
import com.clinic.module.report.dto.RevenuePointVO;
import com.clinic.module.report.mapper.ReportMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ReportService {

    private static final DateTimeFormatter LABEL = DateTimeFormatter.ofPattern("MM-dd");

    private final ReportMapper mapper;

    public ReportService(ReportMapper mapper) {
        this.mapper = mapper;
    }

    public OverviewVO overview() {
        LocalDateTime start = LocalDate.now().atStartOfDay();
        return new OverviewVO(mapper.countTodayRegistrations(), mapper.countCharges(start),
                mapper.sumRevenue(start), mapper.countPendingCharge(), mapper.countPendingDispense());
    }

    public List<ChartPointVO> visitTrend(int days) {
        int span = normalize(days, 7, 31);
        LocalDateTime start = LocalDate.now().minusDays(span - 1L).atStartOfDay();
        Map<String, Long> values = toLongMap(mapper.visitTrend(start));
        List<ChartPointVO> result = new ArrayList<>();
        for (int i = span - 1; i >= 0; i--) {
            String label = LocalDate.now().minusDays(i).format(LABEL);
            result.add(new ChartPointVO(label, values.getOrDefault(label, 0L)));
        }
        return result;
    }

    public List<RevenuePointVO> revenueTrend(int days) {
        int span = normalize(days, 7, 31);
        LocalDateTime start = LocalDate.now().minusDays(span - 1L).atStartOfDay();
        Map<String, BigDecimal> values = toDecimalMap(mapper.revenueTrend(start));
        List<RevenuePointVO> result = new ArrayList<>();
        for (int i = span - 1; i >= 0; i--) {
            String label = LocalDate.now().minusDays(i).format(LABEL);
            result.add(new RevenuePointVO(label, values.getOrDefault(label, BigDecimal.ZERO)));
        }
        return result;
    }

    public List<ChartPointVO> deptDistribution(int days) {
        int span = normalize(days, 30, 90);
        return mapper.deptDistribution(LocalDate.now().minusDays(span - 1L).atStartOfDay())
                .stream().map(this::toPoint).toList();
    }

    public List<ChartPointVO> medicineTop(int days, int limit) {
        int span = normalize(days, 30, 90);
        int size = limit <= 0 ? 10 : Math.min(limit, 20);
        return mapper.medicineTop(LocalDate.now().minusDays(span - 1L).atStartOfDay(), size)
                .stream().map(this::toPoint).toList();
    }

    public List<ChartPointVO> slotHeat(int days) {
        int span = normalize(days, 7, 31);
        return mapper.slotHeat(LocalDate.now().minusDays(span - 1L).atStartOfDay())
                .stream().map(this::toPoint).toList();
    }

    private int normalize(int days, int fallback, int max) {
        if (days <= 0) {
            return fallback;
        }
        return Math.min(days, max);
    }

    private ChartPointVO toPoint(Map<String, Object> row) {
        String label = String.valueOf(row.get("label"));
        long value = row.get("value") == null ? 0L : ((Number) row.get("value")).longValue();
        return new ChartPointVO(label, value);
    }

    private Map<String, Long> toLongMap(List<Map<String, Object>> rows) {
        Map<String, Long> map = new LinkedHashMap<>();
        rows.forEach(row -> map.put(String.valueOf(row.get("label")),
                row.get("value") == null ? 0L : ((Number) row.get("value")).longValue()));
        return map;
    }

    private Map<String, BigDecimal> toDecimalMap(List<Map<String, Object>> rows) {
        Map<String, BigDecimal> map = new LinkedHashMap<>();
        rows.forEach(row -> map.put(String.valueOf(row.get("label")),
                row.get("value") == null ? BigDecimal.ZERO : new BigDecimal(row.get("value").toString())));
        return map;
    }
}
