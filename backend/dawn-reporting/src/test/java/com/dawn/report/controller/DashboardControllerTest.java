package com.dawn.report.controller;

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
class DashboardControllerTest {

    @Mock DashboardService dashboardService;
    @InjectMocks DashboardController controller;

    @Test
    void returnsAllDashboardEndpoints() {
        DashboardFilterRequest req = new DashboardFilterRequest();
        when(dashboardService.getSummary(req)).thenReturn(new DashboardResponse());
        when(dashboardService.getMetrics(req)).thenReturn(new MetricsResponse());
        when(dashboardService.getRevenueOverTime(req)).thenReturn(List.of());
        when(dashboardService.getTopMovies(req)).thenReturn(List.of());
        when(dashboardService.getTopTheaters(req)).thenReturn(List.of());
        when(dashboardService.getPaymentDistribution(req)).thenReturn(List.of());

        assertThat(controller.summary(req).getStatusCode().value()).isEqualTo(200);
        assertThat(controller.getMetrics(req).getStatusCode().value()).isEqualTo(200);
        assertThat(controller.getRevenue(req).getStatusCode().value()).isEqualTo(200);
        assertThat(controller.getTopMovies(req).getStatusCode().value()).isEqualTo(200);
        assertThat(controller.getTopTheaters(req).getStatusCode().value()).isEqualTo(200);
        assertThat(controller.getPaymentDistribution(req).getStatusCode().value()).isEqualTo(200);
    }
}
