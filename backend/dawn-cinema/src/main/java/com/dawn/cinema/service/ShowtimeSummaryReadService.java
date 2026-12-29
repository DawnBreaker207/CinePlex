package com.dawn.cinema.service;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Time;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Composite read-only summary service using Spring {@link JdbcClient} + Java 21 Virtual Threads
 * fan-out (Auction pattern §9.1) to fetch showtime metadata, seat availability counts,
 * and active pricing base rates in parallel with zero Hibernate entity-graph overhead.
 */
@Service
public class ShowtimeSummaryReadService {

    private final JdbcClient jdbcClient;

    public ShowtimeSummaryReadService(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public record ShowtimeMeta(
            Long id,
            Long movieId,
            Long roomId,
            Date showDate,
            Time showTime,
            BigDecimal price,
            BigDecimal vipPrice,
            String status
    ) {
    }

    public record SeatCounts(long total, long available, long hold, long booked) {
    }

    public record ShowtimeSummary(ShowtimeMeta showtime, SeatCounts seatCounts, Map<String, BigDecimal> basePrices) {
    }

    public Optional<ShowtimeSummary> getSummary(Long showtimeId) {
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<Optional<ShowtimeMeta>> metaFuture = executor.submit(() -> queryMeta(showtimeId));
            Future<SeatCounts> countsFuture = executor.submit(() -> querySeatCounts(showtimeId));
            Future<Map<String, BigDecimal>> pricesFuture = executor.submit(this::queryBasePrices);

            Optional<ShowtimeMeta> meta = metaFuture.get();
            if (meta.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(new ShowtimeSummary(meta.get(), countsFuture.get(), pricesFuture.get()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while assembling showtime summary", e);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to assemble showtime summary", e);
        }
    }

    private Optional<ShowtimeMeta> queryMeta(Long showtimeId) {
        return jdbcClient.sql("""
                        SELECT id, movie_id, room_id, show_date, show_time, price, vip_price, status
                        FROM showtime
                        WHERE id = :id
                        """)
                .param("id", showtimeId)
                .query((rs, rowNum) -> new ShowtimeMeta(
                        rs.getLong("id"),
                        rs.getLong("movie_id"),
                        rs.getLong("room_id"),
                        rs.getDate("show_date"),
                        rs.getTime("show_time"),
                        rs.getBigDecimal("price"),
                        rs.getBigDecimal("vip_price"),
                        rs.getString("status")
                ))
                .optional();
    }

    private SeatCounts querySeatCounts(Long showtimeId) {
        return jdbcClient.sql("""
                        SELECT
                          COUNT(*) AS total,
                          SUM(CASE WHEN status = 'AVAILABLE' THEN 1 ELSE 0 END) AS available,
                          SUM(CASE WHEN status = 'HOLD' THEN 1 ELSE 0 END) AS hold,
                          SUM(CASE WHEN status = 'BOOKED' THEN 1 ELSE 0 END) AS booked
                        FROM seat_instance
                        WHERE showtime_id = :id
                        """)
                .param("id", showtimeId)
                .query((rs, rowNum) -> new SeatCounts(
                        rs.getLong("total"),
                        rs.getLong("available"),
                        rs.getLong("hold"),
                        rs.getLong("booked")
                ))
                .single();
    }

    private Map<String, BigDecimal> queryBasePrices() {
        var rows = jdbcClient.sql("SELECT seat_type, price FROM seat_base_prices")
                .query((rs, rowNum) -> Map.entry(rs.getString("seat_type"), rs.getBigDecimal("price")))
                .list();
        var map = new java.util.LinkedHashMap<String, BigDecimal>();
        for (var e : rows) {
            map.put(e.getKey(), e.getValue());
        }
        return map;
    }
}
