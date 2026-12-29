package com.dawn.web.it;

import com.dawn.cinema.service.SeatReadQueryService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DelegatingDataSource;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Regression guard preventing N+1 SQL queries on the hot seat-map read endpoint.
 * Run with {@code mvn test -Pintegration -pl dawn-web -Dtest=QueryCountIT}.
 */
@Tag("integration")
@DisplayName("PERF-Q1: SeatReadQueryService Zero N+1 Query Count Guard")
class QueryCountIT {

    @Test
    void seatMapReadExecutesExactlyOneSqlQueryRegardlessOfSeatCount() {
        JdbcTemplate realJdbc = SharedContainers.jdbc();
        AtomicInteger statements = new AtomicInteger();

        DataSource countingDs = new DelegatingDataSource(realJdbc.getDataSource()) {
            @Override
            public Connection getConnection() throws SQLException {
                Connection target = super.getConnection();
                return (Connection) Proxy.newProxyInstance(
                        Connection.class.getClassLoader(),
                        new Class[]{Connection.class},
                        (proxy, method, args) -> {
                            String name = method.getName();
                            if ("prepareStatement".equals(name) || "createStatement".equals(name)) {
                                statements.incrementAndGet();
                            }
                            return method.invoke(target, args);
                        });
            }
        };

        // Seed 1 showtime with 40 seats
        realJdbc.update("INSERT INTO movie (title, duration) VALUES ('QC Movie', 90)");
        Long movieId = realJdbc.queryForObject("SELECT id FROM movie WHERE title = 'QC Movie'", Long.class);
        realJdbc.update("INSERT INTO theater (name) VALUES ('QC Theater')");
        Long theaterId = realJdbc.queryForObject("SELECT id FROM theater WHERE name = 'QC Theater'", Long.class);
        realJdbc.update("INSERT INTO room (theater_id, name, total_seats) VALUES (?, 'Room QC', 40)", theaterId);
        Long roomId = realJdbc.queryForObject("SELECT id FROM room WHERE name = 'Room QC' AND theater_id = ?", Long.class, theaterId);
        realJdbc.update("INSERT INTO showtime (movie_id, room_id, show_date, show_time, price, status) VALUES (?, ?, '2026-12-30', '20:00:00', 75000, 'ACTIVE')",
                movieId, roomId);
        Long showtimeId = realJdbc.queryForObject("SELECT id FROM showtime WHERE movie_id = ? AND room_id = ?", Long.class, movieId, roomId);

        for (int i = 1; i <= 40; i++) {
            realJdbc.update("INSERT INTO seat_template (room_id, row_label, seat_number, seat_type) VALUES (?, 'A', ?, 'NORMAL')", roomId, i);
            Long tplId = realJdbc.queryForObject("SELECT id FROM seat_template WHERE room_id = ? AND seat_number = ?", Long.class, roomId, i);
            realJdbc.update("INSERT INTO seat_instance (showtime_id, seat_template_id, status, price) VALUES (?, ?, 'AVAILABLE', 75000)", showtimeId, tplId);
        }

        SeatReadQueryService service = new SeatReadQueryService(JdbcClient.create(countingDs));
        statements.set(0);
        var seats = service.findSeatsFast(showtimeId);

        assertThat(seats).hasSize(40);
        assertThat(statements.get())
                .as("SeatReadQueryService must fetch 40 seats in 1 SQL JOIN (zero N+1)")
                .isEqualTo(1);
    }
}
