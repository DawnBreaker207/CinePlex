package com.dawn.ai.service;

import com.dawn.report.api.ReportingModuleApi;
import com.dawn.report.dto.request.DashboardFilterRequest;
import com.dawn.report.dto.response.MetricsResponse;
import dev.langchain4j.agent.tool.Tool;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class AnalyticsTools {

    private final ReportingModuleApi reportingApi;
    private final Clock clock;

    @Tool("Lấy các chỉ số tổng quan (Doanh thu, vé bán, rạp hoạt động) trong khoảng thời gian. Date format: YYYY-MM-DD")
    public String getMetrics(String startDate, String endDate, Long movieId, Long theaterId) {
        try {
            DashboardFilterRequest req = createRequest(startDate, endDate, movieId, theaterId);
            MetricsResponse metrics = reportingApi.getMetrics(req);
            if (metrics == null) {
                return "Không có dữ liệu tổng quan trong giai đoạn này.";
            }
            long ticketsSold = metrics.getTicketsSold() != null ? metrics.getTicketsSold() : 0L;
            long activeTheaters = metrics.getActiveTheaters() != null ? metrics.getActiveTheaters() : 0L;
            double seatUtilization = metrics.getSeatUtilization() != null ? metrics.getSeatUtilization() : 0.0;

            return String.format("""
                            Dữ liệu từ %s đến %s:
                            - Tổng doanh thu: %s
                            - Số vé bán ra: %d
                            - Số rạp hoạt động: %d
                            - Tỉ lệ lấp đầy ghế: %.2f%%
                            """,
                    req.getStartDate(), req.getEndDate(),
                    formatMoney(metrics.getTotalRevenue()),
                    ticketsSold,
                    activeTheaters,
                    seatUtilization);
        } catch (RuntimeException e) {
            log.error("Failed to get metrics", e);
            return "Lỗi khi lấy dữ liệu tổng quan. Vui lòng thử lại.";
        }
    }

    @Tool("Lấy dữ liệu biểu đồ xu hướng doanh thu theo thời gian. Date format: YYYY-MM-DD")
    public String getRevenueTrend(String startDate, String endDate, Long theaterId) {
        try {
            DashboardFilterRequest req = createRequest(startDate, endDate, null, theaterId);
            var data = reportingApi.getRevenueOverTime(req);
            if (data == null || data.isEmpty()) {
                return "Không có dữ liệu doanh thu trong giai đoạn này.";
            }
            return data.stream()
                    .map(d -> String.format("[%s: %s]", d.getDate(), formatMoney(d.getRevenue())))
                    .collect(Collectors.joining(", "));
        } catch (RuntimeException e) {
            log.error("Failed to get revenue trend", e);
            return "Lỗi khi lấy xu hướng doanh thu. Vui lòng thử lại.";
        }
    }

    @Tool("Lấy danh sách các phim có doanh thu cao nhất. Date format: YYYY-MM-DD")
    public String getTopMovies(String startDate, String endDate) {
        try {
            DashboardFilterRequest req = createRequest(startDate, endDate, null, null);
            var data = reportingApi.getTopMovies(req);
            if (data == null || data.isEmpty()) {
                return "Không có dữ liệu phim nổi bật trong giai đoạn này.";
            }
            return data.stream()
                    .map(m -> String.format("- %s (Doanh thu: %s)", m.getMovieName(), formatMoney(m.getRevenue())))
                    .collect(Collectors.joining("\n"));
        } catch (RuntimeException e) {
            log.error("Failed to get top movies", e);
            return "Lỗi khi lấy danh sách phim doanh thu cao nhất. Vui lòng thử lại.";
        }
    }

    @Tool("Lấy danh sách các rạp phim có doanh thu cao nhất. Date format: YYYY-MM-DD")
    public String getTopTheaters(String startDate, String endDate) {
        try {
            DashboardFilterRequest req = createRequest(startDate, endDate, null, null);
            var data = reportingApi.getTopTheaters(req);
            if (data == null || data.isEmpty()) {
                return "Không có dữ liệu rạp nổi bật trong giai đoạn này.";
            }
            return data.stream()
                    .map(m -> String.format("- %s (Doanh thu: %s)", m.getTheaterName(), formatMoney(m.getTotalRevenue())))
                    .collect(Collectors.joining("\n"));
        } catch (RuntimeException e) {
            log.error("Failed to get top theaters", e);
            return "Lỗi khi lấy danh sách rạp doanh thu cao nhất. Vui lòng thử lại.";
        }
    }

    private String formatMoney(Number amount) {
        if (amount == null) {
            return "0 VNĐ";
        }
        return String.format("%,.0f VNĐ", amount.doubleValue());
    }

    private DashboardFilterRequest createRequest(String startDate, String endDate, Long movieId, Long theaterId) {
        LocalDate today = LocalDate.now(clock);
        LocalDate start = today.minusDays(30);
        LocalDate end = today;
        try {
            if (startDate != null && !startDate.isBlank() && !"null".equalsIgnoreCase(startDate)) {
                start = LocalDate.parse(startDate);
            }
            if (endDate != null && !endDate.isBlank() && !"null".equalsIgnoreCase(endDate)) {
                end = LocalDate.parse(endDate);
            }
        } catch (DateTimeParseException e) {
            log.warn("AI sent invalid date format. Start: {}, End: {}. Using default.", startDate, endDate);
        }

        Long finalMovieId = (movieId != null && movieId == 0) ? null : movieId;
        Long finalTheaterId = (theaterId != null && theaterId == 0) ? null : theaterId;

        return DashboardFilterRequest.builder()
                .startDate(start)
                .endDate(end)
                .movieId(finalMovieId)
                .theaterId(finalTheaterId)
                .build();
    }
}
