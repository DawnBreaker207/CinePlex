package com.dawn.ai.service;

import com.dawn.ai.dto.DailyForecast;
import com.dawn.report.api.ReportingModuleApi;
import com.dawn.report.dto.request.DashboardFilterRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Read-only demand forecast (no auto-pricing); day-of-week average including zero-revenue days.
@Service
@RequiredArgsConstructor
@Slf4j
public class ForecastService {

    private static final int HISTORY_DAYS = 90;
    private static final int DEFAULT_DAYS = 7;
    private static final int MAX_DAYS = 30;

    private final ReportingModuleApi reportingApi;
    private final Clock clock;

    public List<DailyForecast> forecastRevenue(Integer days) {
        int horizon = (days == null || days < 1) ? DEFAULT_DAYS : Math.min(days, MAX_DAYS);
        LocalDate today = LocalDate.now(clock);
        LocalDate start = today.minusDays(HISTORY_DAYS);

        Map<LocalDate, Double> byDate = new HashMap<>();
        try {
            reportingApi.getRevenueOverTime(DashboardFilterRequest.builder()
                            .startDate(start)
                            .endDate(today)
                            .build())
                    .forEach(p -> {
                        if (p.getDate() != null && p.getRevenue() != null) {
                            byDate.merge(p.getDate(), p.getRevenue().doubleValue(), Double::sum);
                        }
                    });
        } catch (RuntimeException e) {
            log.warn("Revenue history unavailable, forecast aborted", e);
            return List.of();
        }

        // Fill zero-revenue days omitted by SQL GROUP BY so averages are not systematically inflated.
        Map<DayOfWeek, double[]> totals = new EnumMap<>(DayOfWeek.class);
        for (LocalDate d = start; !d.isAfter(today); d = d.plusDays(1)) {
            double revenue = byDate.getOrDefault(d, 0.0);
            double[] acc = totals.computeIfAbsent(d.getDayOfWeek(), dow -> new double[2]);
            acc[0] += revenue;
            acc[1] += 1;
        }

        List<DailyForecast> out = new ArrayList<>();
        for (int i = 1; i <= horizon; i++) {
            LocalDate date = today.plusDays(i);
            double[] acc = totals.getOrDefault(date.getDayOfWeek(), new double[2]);
            double projected = acc[1] == 0 ? 0.0 : acc[0] / acc[1];
            out.add(new DailyForecast(date, date.getDayOfWeek().name(), projected, (int) acc[1]));
        }
        return out;
    }
}
