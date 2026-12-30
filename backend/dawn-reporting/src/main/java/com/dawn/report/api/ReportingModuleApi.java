package com.dawn.report.api;

import com.dawn.report.dto.request.DashboardFilterRequest;
import com.dawn.report.dto.response.DashboardResponse;
import com.dawn.report.dto.response.MetricsResponse;
import com.dawn.report.dto.response.RevenuePointResponse;
import com.dawn.report.dto.response.TopMovieResponse;
import com.dawn.report.dto.response.TopTheaterResponse;

import java.util.List;

public interface ReportingModuleApi {
    MetricsResponse getMetrics(DashboardFilterRequest req);

    List<TopMovieResponse> getTopMovies(DashboardFilterRequest req);

    List<TopTheaterResponse> getTopTheaters(DashboardFilterRequest req);

    DashboardResponse getSummary(DashboardFilterRequest req);

    List<RevenuePointResponse> getRevenueOverTime(DashboardFilterRequest req);
}
