package com.dawn.common.core.outbox;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface OutboxRepository extends JpaRepository<Outbox, Long> {

    @Query(value = """
            SELECT *
            FROM outbox
            WHERE status = :status
            ORDER BY created_at ASC
            LIMIT 100
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<Outbox> claimNextBatch(@Param("status") String status);

    boolean existsByEventTypeAndAggregateId(String eventType, String aggregateId);

    List<Outbox> findByStatusInAndUpdatedAtBefore(List<String> statuses, Instant cutoff);
}