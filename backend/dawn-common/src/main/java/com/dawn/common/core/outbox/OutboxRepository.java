package com.dawn.common.core.outbox;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface OutboxRepository extends JpaRepository<Outbox, Long> {

    @Query(value = """
            SELECT id, event_type, aggregate_type, exchange, routing_key, aggregate_id,
                   payload, status, attempts, last_error, created_at, updated_at, version, retry_cycle
            FROM outbox
            WHERE status = :status
            ORDER BY created_at ASC
            LIMIT 100
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<Outbox> claimNextBatch(@Param("status") String status);

    @Modifying
    @Query(value = """
            UPDATE outbox
            SET status = 'PENDING', updated_at = :now
            WHERE status = 'PROCESSING' AND updated_at < :staleCutoff
            """, nativeQuery = true)
    int reclaimStaleProcessing(@Param("staleCutoff") Instant staleCutoff, @Param("now") Instant now);

    boolean existsByEventTypeAndAggregateId(String eventType, String aggregateId);

    List<Outbox> findByStatusInAndUpdatedAtBefore(List<String> statuses, Instant cutoff);
}