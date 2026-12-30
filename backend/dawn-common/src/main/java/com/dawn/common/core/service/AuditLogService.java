package com.dawn.common.core.service;

import com.dawn.common.core.model.AuditLog;
import com.dawn.common.core.repository.AuditLogRepository;
import com.dawn.common.infra.web.ClientIps;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuditLogService {

    private static final int VERIFY_BATCH_SIZE = 500;

    private final AuditLogRepository auditLogRepository;
    private final AuditBatchWriter auditBatchWriter;

    public static String clientIp() {
        return ClientIps.currentRequestIp();
    }

    public void record(String action, String entity, String entityId, Long actorId,
                       String fromState, String toState, String metadata,
                       String status, String ipAddress, String oldValue, String newValue) {
        AuditLog entry = AuditLog.builder()
                .action(action)
                .entity(entity)
                .entityId(entityId)
                .actorId(actorId)
                .fromState(fromState)
                .toState(toState)
                .metadata(metadata != null && metadata.length() > 4096 ? metadata.substring(0, 4096) : metadata)
                .status(status)
                .ipAddress(ipAddress)
                .oldValue(oldValue)
                .newValue(newValue)
                .build();
        auditBatchWriter.enqueue(entry);
    }

    @Transactional(readOnly = true)
    public Page<AuditLog> search(String action, String entity, Long userId, String status,
                                 Instant from, Instant to, Pageable pageable) {
        return auditLogRepository.findAll(filter(action, entity, userId, status, from, to), pageable);
    }

    /**
     * Keyset cursor pagination (O(log N), zero OFFSET, zero COUNT(*)) for 10M-100M audit_log scale.
     */
    @Transactional(readOnly = true)
    public AuditCursorPage searchCursor(String action, String entity, Long userId, String status,
                                        Instant from, Instant to, Long beforeId, int size) {
        int clamped = Math.max(1, Math.min(size, 100));
        Specification<AuditLog> spec = filter(action, entity, userId, status, from, to);
        if (beforeId != null && beforeId > 0) {
            spec = spec.and((root, query, cb) -> cb.lessThan(root.get("id"), beforeId));
        }
        List<AuditLog> rows = auditLogRepository.findAll(
                spec, PageRequest.of(0, clamped + 1, Sort.by(Sort.Direction.DESC, "id"))).getContent();
        boolean hasMore = rows.size() > clamped;
        List<AuditLog> items = hasMore ? rows.subList(0, clamped) : rows;
        Long nextCursor = hasMore && !items.isEmpty() ? items.getLast().getId() : null;
        return new AuditCursorPage(items, nextCursor, hasMore);
    }

    public record AuditCursorPage(List<AuditLog> items, Long nextCursor, boolean hasMore) {
    }

    @Transactional(readOnly = true)
    public AuditChainVerificationResult verifyChain() {
        String expectedPrev = AuditHashChain.GENESIS_HASH;
        long afterId = 0L;
        long checked = 0L;
        while (true) {
            List<AuditLog> batch = auditLogRepository.findChainedAfter(afterId, PageRequest.of(0, VERIFY_BATCH_SIZE));
            if (batch.isEmpty()) {
                return new AuditChainVerificationResult(true, checked, null, expectedPrev);
            }
            for (AuditLog entry : batch) {
                checked++;
                if (!AuditHashChain.matches(entry, expectedPrev)) {
                    log.error("Audit log hash chain broken at id={}", entry.getId());
                    return new AuditChainVerificationResult(false, checked, entry.getId(), expectedPrev);
                }
                expectedPrev = entry.getEntryHash();
                afterId = entry.getId();
            }
        }
    }

    public record AuditChainVerificationResult(
            boolean valid,
            long entriesChecked,
            Long brokenAtId,
            String headHash
    ) {
    }

    private static Specification<AuditLog> filter(String action, String entity, Long userId,
                                                  String status, Instant from, Instant to) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (action != null && !action.isBlank()) predicates.add(cb.equal(root.get("action"), action));
            if (entity != null && !entity.isBlank()) predicates.add(cb.equal(root.get("entity"), entity));
            if (userId != null) predicates.add(cb.equal(root.get("actorId"), userId));
            if (status != null && !status.isBlank()) predicates.add(cb.equal(root.get("status"), status));
            if (from != null) predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            if (to != null) predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), to));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
