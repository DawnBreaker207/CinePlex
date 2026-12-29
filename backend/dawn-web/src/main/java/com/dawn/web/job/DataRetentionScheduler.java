package com.dawn.web.job;

import com.dawn.common.core.scheduling.DistributedSchedulerLock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;

/**
 * Chunked data-retention scheduler purging old operational records in small batches
 * so long-lived locks never stall OLTP booking transactions.
 * Note: {@code audit_log} is intentionally untouched here due to DB append-only triggers.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DataRetentionScheduler {

    private static final int BATCH_SIZE = 500;
    private static final int MAX_BATCHES_PER_TABLE = 20;

    private final JdbcTemplate jdbcTemplate;
    private final DistributedSchedulerLock schedulerLock;
    private final Clock clock;

    @Value("${app.retention.operational-days:30}")
    private int operationalDays;

    @Scheduled(cron = "${app.retention.cron:0 15 3 * * *}", zone = "${app.timezone:Asia/Ho_Chi_Minh}")
    public void purgeExpiredOperationalRows() {
        schedulerLock.executeIfAcquired("data-retention-purge", () -> {
            Timestamp cutoff = Timestamp.from(clock.instant().minus(Duration.ofDays(Math.max(7, operationalDays))));
            int outboxDeleted = deleteInChunks(
                    "DELETE FROM outbox WHERE status = 'SENT' AND updated_at < ? LIMIT ?", cutoff);
            int processedDeleted = deleteInChunks(
                    "DELETE FROM processed_events WHERE processed_at < ? LIMIT ?", cutoff);
            int tokensDeleted = deleteInChunks(
                    "DELETE FROM refresh_tokens WHERE (revoked = 1 OR expiry_date < ?) AND created_at < ? LIMIT ?",
                    cutoff, cutoff);
            log.info("Data retention purge complete: outbox={}, processed_events={}, refresh_tokens={}",
                    outboxDeleted, processedDeleted, tokensDeleted);
        });
    }

    private int deleteInChunks(String sql, Timestamp cutoff) {
        int total = 0;
        for (int i = 0; i < MAX_BATCHES_PER_TABLE; i++) {
            int deleted = jdbcTemplate.update(sql, cutoff, BATCH_SIZE);
            total += deleted;
            if (deleted < BATCH_SIZE) {
                break;
            }
        }
        return total;
    }

    private int deleteInChunks(String sql, Timestamp cutoff1, Timestamp cutoff2) {
        int total = 0;
        for (int i = 0; i < MAX_BATCHES_PER_TABLE; i++) {
            int deleted = jdbcTemplate.update(sql, cutoff1, cutoff2, BATCH_SIZE);
            total += deleted;
            if (deleted < BATCH_SIZE) {
                break;
            }
        }
        return total;
    }
}
