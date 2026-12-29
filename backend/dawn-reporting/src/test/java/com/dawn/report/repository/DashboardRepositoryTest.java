package com.dawn.report.repository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardRepositoryTest {

    @Mock
    private NamedParameterJdbcTemplate jdbcTemplate;

    @Test
    void revenueDateRangeUsesLocalMidnightAsUtcExclusiveBounds() {
        Clock clock = Clock.fixed(
                Instant.parse("2026-01-02T12:00:00Z"),
                ZoneId.of("Asia/Ho_Chi_Minh"));
        DashboardRepository repository = new DashboardRepository(jdbcTemplate, clock);
        when(jdbcTemplate.queryForObject(anyString(), any(MapSqlParameterSource.class), eq(Double.class)))
                .thenReturn(250.0);

        repository.getTotalRevenue(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 2), null, null);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<MapSqlParameterSource> parameters = ArgumentCaptor.forClass(MapSqlParameterSource.class);
        verify(jdbcTemplate).queryForObject(sql.capture(), parameters.capture(), eq(Double.class));
        assertThat(sql.getValue()).contains("p.paid_at < :to");
        assertThat(sql.getValue()).doesNotContain("is_active", "s.status = 'ACTIVE'");
        assertThat(parameters.getValue().getValue("from"))
                .isEqualTo(LocalDateTime.of(2025, 12, 31, 17, 0));
        assertThat(parameters.getValue().getValue("to"))
                .isEqualTo(LocalDateTime.of(2026, 1, 2, 17, 0));
    }

    @Test
    void showtimeDateRangeRemainsLocalAndExclusive() {
        Clock clock = Clock.fixed(
                Instant.parse("2026-01-02T12:00:00Z"),
                ZoneId.of("Asia/Ho_Chi_Minh"));
        DashboardRepository repository = new DashboardRepository(jdbcTemplate, clock);
        when(jdbcTemplate.queryForObject(anyString(), any(MapSqlParameterSource.class), eq(Double.class)))
                .thenReturn(75.0);

        repository.getSeatUtilization(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 2), null);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<MapSqlParameterSource> parameters = ArgumentCaptor.forClass(MapSqlParameterSource.class);
        verify(jdbcTemplate).queryForObject(sql.capture(), parameters.capture(), eq(Double.class));
        assertThat(sql.getValue()).contains("s.show_date < :toDateExclusive");
        assertThat(parameters.getValue().getValue("fromDate")).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(parameters.getValue().getValue("toDateExclusive")).isEqualTo(LocalDate.of(2026, 1, 3));
    }
}
