package com.dawn.report.repository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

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
        JdbcClient client = JdbcClient.create(jdbcTemplate);
        DashboardRepository repository = new DashboardRepository(
                client, clock, new DashboardRankingRepository(client, clock));
        when(jdbcTemplate.query(anyString(), any(SqlParameterSource.class), any(RowMapper.class)))
                .thenReturn(List.of(250.0));

        repository.getTotalRevenue(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 2), null, null);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<SqlParameterSource> parameters = ArgumentCaptor.forClass(SqlParameterSource.class);
        verify(jdbcTemplate).query(sql.capture(), parameters.capture(), any(RowMapper.class));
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
        JdbcClient client = JdbcClient.create(jdbcTemplate);
        DashboardRepository repository = new DashboardRepository(
                client, clock, new DashboardRankingRepository(client, clock));
        when(jdbcTemplate.query(anyString(), any(SqlParameterSource.class), any(RowMapper.class)))
                .thenReturn(List.of(75.0));

        repository.getSeatUtilization(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 2), null);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<SqlParameterSource> parameters = ArgumentCaptor.forClass(SqlParameterSource.class);
        verify(jdbcTemplate).query(sql.capture(), parameters.capture(), any(RowMapper.class));
        assertThat(sql.getValue()).contains("s.show_date < :toDateExclusive");
        assertThat(parameters.getValue().getValue("fromDate")).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(parameters.getValue().getValue("toDateExclusive")).isEqualTo(LocalDate.of(2026, 1, 3));
    }
}
