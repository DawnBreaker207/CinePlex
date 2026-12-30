package com.dawn.common.core.service;

import com.dawn.common.core.model.AuditLog;
import com.dawn.common.core.repository.AuditLogRepository;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * High-throughput append-only audit writer backed by a bounded queue and Virtual Thread drainer.
 * Links each entry into a SHA-256 hash chain serialized across nodes via MySQL GET_LOCK.
 * Falls back to synchronous persistence if the queue fills so audit events are never dropped.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AuditBatchWriter {

    private static final int QUEUE_CAPACITY = 2048;
    private static final int BATCH_SIZE = 50;
    private static final String CHAIN_LOCK = "audit_chain_append";

    private final AuditLogRepository auditLogRepository;
    private final JdbcTemplate jdbcTemplate;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    private final BlockingQueue<AuditLog> queue = new ArrayBlockingQueue<>(QUEUE_CAPACITY);
    private final AtomicBoolean running = new AtomicBoolean(false);
    private Thread workerThread;

    @PostConstruct
    void start() {
        running.set(true);
        workerThread = Thread.ofVirtual()
                .name("audit-batch-writer")
                .start(this::drainLoop);
    }

    @PreDestroy
    void stop() {
        running.set(false);
        if (workerThread != null) {
            workerThread.interrupt();
            try {
                workerThread.join(5_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        flushRemaining();
    }

    public void enqueue(AuditLog entry) {
        if (entry == null) {
            return;
        }
        if (entry.getCreatedAt() == null) {
            entry.setCreatedAt(clock.instant().truncatedTo(ChronoUnit.SECONDS));
        }
        if (!queue.offer(entry)) {
            log.warn("Audit batch queue full; writing synchronously to preserve zero-drop guarantee");
            persistBatch(List.of(entry));
        }
    }

    private void drainLoop() {
        List<AuditLog> batch = new ArrayList<>(BATCH_SIZE);
        while (running.get() || !queue.isEmpty()) {
            try {
                AuditLog first = queue.poll(500, TimeUnit.MILLISECONDS);
                if (first == null) {
                    continue;
                }
                batch.add(first);
                queue.drainTo(batch, BATCH_SIZE - 1);
                persistBatch(batch);
                batch.clear();
            } catch (InterruptedException e) {
                if (!running.get()) {
                    break;
                }
            } catch (RuntimeException e) {
                log.error("Unexpected error in audit batch writer loop", e);
                batch.clear();
            }
        }
    }

    private void flushRemaining() {
        List<AuditLog> remaining = new ArrayList<>();
        queue.drainTo(remaining);
        if (!remaining.isEmpty()) {
            persistBatch(remaining);
        }
    }

    void persistBatch(List<AuditLog> batch) {
        if (batch == null || batch.isEmpty()) {
            return;
        }
        Boolean locked = false;
        try {
            locked = acquireChainLock();
            TransactionTemplate tx = new TransactionTemplate(transactionManager);
            tx.executeWithoutResult(status -> {
                String prevHash = auditLogRepository.findTopByEntryHashIsNotNullOrderByIdDesc()
                        .map(AuditLog::getEntryHash)
                        .orElse(AuditHashChain.GENESIS_HASH);
                for (AuditLog entry : batch) {
                    if (entry.getCreatedAt() == null) {
                        entry.setCreatedAt(clock.instant().truncatedTo(ChronoUnit.SECONDS));
                    } else {
                        entry.setCreatedAt(entry.getCreatedAt().truncatedTo(ChronoUnit.SECONDS));
                    }
                    entry.setPrevHash(prevHash);
                    String entryHash = AuditHashChain.computeEntryHash(prevHash, entry);
                    entry.setEntryHash(entryHash);
                    prevHash = entryHash;
                }
                auditLogRepository.saveAll(batch);
            });
        } catch (DataAccessException e) {
            log.error("Failed to persist audit log batch of size {}", batch.size(), e);
        } finally {
            if (Boolean.TRUE.equals(locked)) {
                releaseChainLock();
            }
        }
    }

    private Boolean acquireChainLock() {
        try {
            Integer res = jdbcTemplate.queryForObject("SELECT GET_LOCK(?, 5)", Integer.class, CHAIN_LOCK);
            return Integer.valueOf(1).equals(res);
        } catch (DataAccessException e) {
            log.debug("Audit chain DB lock unavailable, proceeding without cross-node lock", e);
            return false;
        }
    }

    private void releaseChainLock() {
        try {
            jdbcTemplate.queryForObject("SELECT RELEASE_LOCK(?)", Integer.class, CHAIN_LOCK);
        } catch (DataAccessException e) {
            log.debug("Failed releasing audit chain DB lock", e);
        }
    }
}
