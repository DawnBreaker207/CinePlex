package com.dawn.ai.service;

import com.dawn.report.api.ReportingModuleApi;
import com.dawn.report.dto.response.RevenuePointResponse;
import com.dawn.ai.dto.DailyForecast;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("ForecastService")
class ForecastServiceTest {

    @Mock
    ReportingModuleApi reportingApi;

    @org.mockito.Spy
    Clock clock = Clock.systemUTC();

    @InjectMocks
    ForecastService service;

    private static RevenuePointResponse point(LocalDate date, long revenue) {
        return RevenuePointResponse.builder().date(date).revenue(revenue).build();
    }

    private static LocalDate pastMonday(int weeksAgo) {
        LocalDate today = LocalDate.now();
        LocalDate monday = today.minusDays((today.getDayOfWeek().getValue() - DayOfWeek.MONDAY.getValue() + 7) % 7);
        return monday.minusWeeks(weeksAgo);
    }

    @Nested
    @DisplayName("forecastRevenue")
    class ForecastRevenue {

        @Test
        @DisplayName("averages same weekday across full 90-day window including zero-revenue days")
        void averagesSameWeekday() {
            when(reportingApi.getRevenueOverTime(any())).thenReturn(List.of(
                    point(pastMonday(1), 100L),
                    point(pastMonday(2), 300L)));

            List<DailyForecast> result = service.forecastRevenue(7);

            assertThat(result).hasSize(7);
            DailyForecast nextMonday = result.stream()
                    .filter(f -> f.dayOfWeek().equals(DayOfWeek.MONDAY.name()))
                    .findFirst()
                    .orElseThrow();
            assertThat(nextMonday.sampleDays()).isGreaterThanOrEqualTo(12);
            assertThat(nextMonday.projectedRevenue()).isEqualTo(400.0 / nextMonday.sampleDays());
        }

        @Test
        @DisplayName("history down → empty forecast")
        void historyDown_empty() {
            when(reportingApi.getRevenueOverTime(any())).thenThrow(new RuntimeException("db down"));

            assertThat(service.forecastRevenue(7)).isEmpty();
        }

        @Test
        @DisplayName("days capped at 30")
        void daysCapped() {
            when(reportingApi.getRevenueOverTime(any())).thenReturn(List.of());

            assertThat(service.forecastRevenue(500)).hasSize(30);
            assertThat(service.forecastRevenue(0)).hasSize(7);
        }
    }
}
