package com.dawn.web.it;

import com.dawn.common.core.scheduling.DistributedSchedulerLock;
import com.dawn.web.job.DataRetentionScheduler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies {@link DataRetentionScheduler} SQL against real MySQL 8.4 + Flyway V1..V16 schema.
 * Run with {@code mvn test -Pintegration -pl dawn-web -Dtest=DataRetentionSchedulerIT}.
 */
@Tag("integration")
@DisplayName("I1..I3: DataRetentionScheduler & V16 Indexes Real MySQL IT")
class DataRetentionSchedulerIT {

    @Test
    void retentionSchedulerCleansOnlyEligibleRowsAndKeepsFailedOutboxAndReferencedReservations() {
        JdbcTemplate jdbc = SharedContainers.jdbc();
        Instant now = Instant.parse("2026-12-29T10:00:00Z");
        Clock fixedClock = Clock.fixed(now, ZoneOffset.UTC);

        Timestamp old40d = Timestamp.from(now.minus(Duration.ofDays(40)));
        Timestamp old100d = Timestamp.from(now.minus(Duration.ofDays(100)));
        Timestamp recent1d = Timestamp.from(now.minus(Duration.ofDays(1)));
        Timestamp future30d = Timestamp.from(now.plus(Duration.ofDays(30)));

        // Verify V16 retention indexes exist in MySQL information_schema
        List<String> v16Indexes = jdbc.queryForList(
                """
                SELECT INDEX_NAME FROM information_schema.STATISTICS
                WHERE TABLE_SCHEMA = DATABASE()
                  AND INDEX_NAME IN ('idx_outbox_status_updated', 'idx_processed_events_at', 'idx_refresh_token_created_expiry')
                GROUP BY INDEX_NAME
                """,
                String.class);
        assertThat(v16Indexes).containsExactlyInAnyOrder(
                "idx_outbox_status_updated",
                "idx_processed_events_at",
                "idx_refresh_token_created_expiry");

        // Seed minimal FK parent rows (user, movie, theater, room, showtime)
        jdbc.update("INSERT INTO users (username, email, password) VALUES ('it_ret_u', 'it_ret@test.local', 'hash')");
        Long userId = jdbc.queryForObject("SELECT id FROM users WHERE username = 'it_ret_u'", Long.class);
        jdbc.update("INSERT INTO movie (title, duration) VALUES ('IT Movie', 120)");
        Long movieId = jdbc.queryForObject("SELECT id FROM movie WHERE title = 'IT Movie'", Long.class);
        jdbc.update("INSERT INTO theater (name) VALUES ('IT Theater')");
        Long theaterId = jdbc.queryForObject("SELECT id FROM theater WHERE name = 'IT Theater'", Long.class);
        jdbc.update("INSERT INTO room (theater_id, name, total_seats) VALUES (?, 'Room IT', 50)", theaterId);
        Long roomId = jdbc.queryForObject("SELECT id FROM room WHERE name = 'Room IT' AND theater_id = ?", Long.class, theaterId);
        jdbc.update("INSERT INTO showtime (movie_id, room_id, show_date, show_time, price, status) VALUES (?, ?, '2026-12-30', '19:00:00', 75000, 'ACTIVE')",
                movieId, roomId);
        Long showtimeId = jdbc.queryForObject("SELECT id FROM showtime WHERE movie_id = ? AND room_id = ?", Long.class, movieId, roomId);

        // 1. refresh_token: old revoked (DELETE), old expired (DELETE), recent active (KEEP)
        jdbc.update("INSERT INTO refresh_token (user_id, token_hash, expiry_date, created_at, revoked_at) VALUES (?, 'h_revoked', ?, ?, ?)",
                userId, future30d, old40d, old40d);
        jdbc.update("INSERT INTO refresh_token (user_id, token_hash, expiry_date, created_at, revoked_at) VALUES (?, 'h_expired', ?, ?, NULL)",
                userId, old40d, old40d);
        jdbc.update("INSERT INTO refresh_token (user_id, token_hash, expiry_date, created_at, revoked_at) VALUES (?, 'h_active', ?, ?, NULL)",
                userId, future30d, recent1d);

        // 2. outbox: old SENT (DELETE), old FAILED (KEEP), recent SENT (KEEP)
        jdbc.update("INSERT INTO outbox (event_type, aggregate_id, status, updated_at) VALUES ('T_OLD_SENT', 'agg1', 'SENT', ?)", old40d);
        jdbc.update("INSERT INTO outbox (event_type, aggregate_id, status, updated_at) VALUES ('T_OLD_FAIL', 'agg2', 'FAILED', ?)", old40d);
        jdbc.update("INSERT INTO outbox (event_type, aggregate_id, status, updated_at) VALUES ('T_NEW_SENT', 'agg3', 'SENT', ?)", recent1d);

        // 3. processed_events: old (DELETE), recent (KEEP)
        jdbc.update("INSERT INTO processed_events (event_id, processed_at) VALUES ('evt_old', ?)", old40d);
        jdbc.update("INSERT INTO processed_events (event_id, processed_at) VALUES ('evt_new', ?)", recent1d);

        // 4. reservation: old unreferenced EXPIRED (DELETE), old CONFIRMED (KEEP), old EXPIRED with payment (KEEP)
        jdbc.update("INSERT INTO reservation (reservation_code, showtime_id, user_id, status, is_paid, total_amount, created_at) VALUES ('RES_OLD_EXP', ?, ?, 'EXPIRED', 0, 100000, ?)",
                showtimeId, userId, old100d);
        jdbc.update("INSERT INTO reservation (reservation_code, showtime_id, user_id, status, is_paid, total_amount, created_at) VALUES ('RES_OLD_CONF', ?, ?, 'CONFIRMED', 1, 100000, ?)",
                showtimeId, userId, old100d);
        jdbc.update("INSERT INTO reservation (reservation_code, showtime_id, user_id, status, is_paid, total_amount, created_at) VALUES ('RES_OLD_PAID_EXP', ?, ?, 'EXPIRED', 0, 100000, ?)",
                showtimeId, userId, old100d);
        jdbc.update("INSERT INTO payment (reservation_code, payment_intent_id, txn_ref, gateway_response, seat_snapshot, amount, method, status, created_at) VALUES ('RES_OLD_PAID_EXP', 'pi_it_1', 'TXN_IT_1', '{\"raw\":\"big\"}', '[1,2]', 100000, 'VIETQR', 'FAILED', ?)",
                old100d);
        jdbc.update("INSERT INTO payment (reservation_code, payment_intent_id, txn_ref, gateway_response, seat_snapshot, amount, method, status, created_at) VALUES ('RES_OLD_CONF', 'pi_it_2', 'TXN_IT_2', '{\"raw\":\"fresh\"}', '[3]', 100000, 'VIETQR', 'PAID', ?)",
                recent1d);

        // 5. seat_instance anti-bloat: AVAILABLE >7d (DELETE), AVAILABLE 2d (KEEP), BOOKED >7d (KEEP)
        LocalDate today = LocalDate.now(fixedClock);
        Date dateOld10d = Date.valueOf(today.minusDays(10));
        Date dateRecent2d = Date.valueOf(today.minusDays(2));
        jdbc.update("INSERT INTO seat_template (room_id, row_label, seat_number, seat_type) VALUES (?, 'Z', 1, 'NORMAL')", roomId);
        jdbc.update("INSERT INTO seat_template (room_id, row_label, seat_number, seat_type) VALUES (?, 'Z', 2, 'NORMAL')", roomId);
        jdbc.update("INSERT INTO seat_template (room_id, row_label, seat_number, seat_type) VALUES (?, 'Z', 3, 'NORMAL')", roomId);
        Long tpl1 = jdbc.queryForObject("SELECT id FROM seat_template WHERE room_id = ? AND row_label = 'Z' AND seat_number = 1", Long.class, roomId);
        Long tpl2 = jdbc.queryForObject("SELECT id FROM seat_template WHERE room_id = ? AND row_label = 'Z' AND seat_number = 2", Long.class, roomId);
        Long tpl3 = jdbc.queryForObject("SELECT id FROM seat_template WHERE room_id = ? AND row_label = 'Z' AND seat_number = 3", Long.class, roomId);
        jdbc.update("INSERT INTO seat_instance (showtime_id, seat_template_id, show_date, status, price) VALUES (?, ?, ?, 'AVAILABLE', 75000)", showtimeId, tpl1, dateOld10d);
        jdbc.update("INSERT INTO seat_instance (showtime_id, seat_template_id, show_date, status, price) VALUES (?, ?, ?, 'AVAILABLE', 75000)", showtimeId, tpl2, dateRecent2d);
        jdbc.update("INSERT INTO seat_instance (showtime_id, seat_template_id, show_date, status, price) VALUES (?, ?, ?, 'BOOKED', 75000)", showtimeId, tpl3, dateOld10d);

        // 6. user_voucher anti-bloat: unused expired >90d (DELETE) vs USED >90d (KEEP)
        jdbc.update("INSERT INTO vouchers (name, code, start_at, end_at, discount_type, discount_value, status) VALUES ('IT Voucher', 'ITV90', ?, ?, 'FIXED', 10000, 'ACTIVE')",
                old100d, future30d);
        Long voucherId = jdbc.queryForObject("SELECT id FROM vouchers WHERE code = 'ITV90'", Long.class);
        jdbc.update("INSERT INTO user_voucher (user_id, voucher_id, code, status, expired_at) VALUES (?, ?, 'ITV90', 'AVAILABLE', ?)",
                userId, voucherId, old100d);
        jdbc.update("INSERT INTO user_voucher (user_id, voucher_id, code, status, expired_at) VALUES (?, ?, 'ITV90', 'USED', ?)",
                userId, voucherId, old100d);

        DataRetentionScheduler scheduler = new DataRetentionScheduler(
                jdbc, new DistributedSchedulerLock(jdbc), fixedClock);
        boolean executed = scheduler.purgeExpiredOperationalRows();

        assertThat(executed).isTrue();
        assertThat(jdbc.queryForList("SELECT token_hash FROM refresh_token WHERE user_id = ?", String.class, userId))
                .containsExactly("h_active");
        assertThat(jdbc.queryForList("SELECT aggregate_id FROM outbox WHERE aggregate_id IN ('agg1','agg2','agg3')", String.class))
                .containsExactlyInAnyOrder("agg2", "agg3");
        assertThat(jdbc.queryForList("SELECT event_id FROM processed_events WHERE event_id IN ('evt_old','evt_new')", String.class))
                .containsExactly("evt_new");
        assertThat(jdbc.queryForList(
                "SELECT reservation_code FROM reservation WHERE reservation_code IN ('RES_OLD_EXP','RES_OLD_CONF','RES_OLD_PAID_EXP')",
                String.class))
                .containsExactlyInAnyOrder("RES_OLD_CONF", "RES_OLD_PAID_EXP");

        // Verify unsold seat_instance >7d deleted while recent AVAILABLE and BOOKED preserved
        assertThat(jdbc.queryForList(
                "SELECT seat_template_id FROM seat_instance WHERE showtime_id = ? AND seat_template_id IN (?, ?, ?)",
                Long.class, showtimeId, tpl1, tpl2, tpl3))
                .containsExactlyInAnyOrder(tpl2, tpl3);

        // Verify unused expired user_voucher deleted while USED preserved
        assertThat(jdbc.queryForList(
                "SELECT status FROM user_voucher WHERE user_id = ? AND voucher_id = ?",
                String.class, userId, voucherId))
                .containsExactly("USED");

        // Verify old payment JSON/snapshot scrubbed to NULL while recent payment kept intact
        assertThat(jdbc.queryForObject("SELECT gateway_response FROM payment WHERE txn_ref = 'TXN_IT_1'", String.class)).isNull();
        assertThat(jdbc.queryForObject("SELECT seat_snapshot FROM payment WHERE txn_ref = 'TXN_IT_1'", String.class)).isNull();
        assertThat(jdbc.queryForObject("SELECT gateway_response FROM payment WHERE txn_ref = 'TXN_IT_2'", String.class))
                .contains("\"raw\"")
                .contains("\"fresh\"");
    }
}
