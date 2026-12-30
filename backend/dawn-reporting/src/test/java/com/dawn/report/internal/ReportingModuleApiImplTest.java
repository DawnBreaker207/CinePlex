package com.dawn.report.internal;

import com.dawn.report.dto.request.DashboardFilterRequest;
import com.dawn.report.dto.response.DashboardResponse;
import com.dawn.report.dto.response.MetricsResponse;
import com.dawn.report.service.DashboardService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportingModuleApiImplTest {

    @Mock DashboardService dashboardService;
    @InjectMocks ReportingModuleApiImpl api;

    @Test
    void delegatesAllFiveSummaryQueries() {
        DashboardFilterRequest req = new DashboardFilterRequest();
        MetricsResponse metrics = new MetricsResponse();
        DashboardResponse summary = new DashboardResponse();
        when(dashboardService.getMetrics(req)).thenReturn(metrics);
        when(dashboardService.getSummary(req)).thenReturn(summary);
        when(dashboardService.getTopMovies(req)).thenReturn(List.of());
        when(dashboardService.getTopTheaters(req)).thenReturn(List.of());
        when(dashboardService.getRevenueOverTime(req)).thenReturn(List.of());

        assertThat(api.getMetrics(req)).isSameAs(metrics);
        assertThat(api.getSummary(req)).isSameAs(summary);
        assertThat(api.getTopMovies(req)).isEmpty();
        assertThat(api.getTopTheaters(req)).isEmpty();
        assertThat(api.getRevenueOverTime(req)).isEmpty();
    }
}
