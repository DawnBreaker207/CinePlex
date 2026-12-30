package com.dawn.cinema.service;

import com.dawn.cinema.dto.response.SeatResponse;
import com.dawn.common.core.constant.SeatStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Single-query JdbcClient fast path for live seat maps & adjacent seat suggestions.
 * Avoids @Transactional write-tx overhead and Hibernate entity hydration of 120-192 seats per request
 * while keeping seat availability 100% fresh from MySQL.
 */
@Service
public class SeatReadQueryService {

    private final JdbcClient jdbcClient;

    public SeatReadQueryService(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public List<SeatResponse> findSeatsFast(Long showtimeId) {
        return jdbcClient.sql("""
                        SELECT si.id,
                               si.showtime_id,
                               CASE WHEN st.id IS NULL THEN NULL ELSE CONCAT(st.row_label, st.seat_number) END AS seat_number,
                               st.seat_type,
                               si.status,
                               si.reservation_id,
                               si.price
                        FROM seat_instance si
                        LEFT JOIN seat_template st ON st.id = si.seat_template_id
                        WHERE si.showtime_id = :showtimeId
                        """)
                .param("showtimeId", showtimeId)
                .query((rs, rowNum) -> {
                    String statusRaw = rs.getString("status");
                    SeatStatus status = null;
                    if (statusRaw != null && !statusRaw.isBlank()) {
                        try {
                            status = SeatStatus.valueOf(statusRaw);
                        } catch (IllegalArgumentException e) {
                            status = SeatStatus.AVAILABLE;
                        }
                    }
                    return (SeatResponse) SeatResponse.builder()
                            .id(rs.getLong("id"))
                            .showtimeId(rs.getLong("showtime_id"))
                            .seatNumber(rs.getString("seat_number"))
                            .seatType(rs.getString("seat_type"))
                            .status(status)
                            .reservationId(rs.getObject("reservation_id", Long.class))
                            .price(rs.getBigDecimal("price"))
                            .build();
                })
                .list();
    }
}
