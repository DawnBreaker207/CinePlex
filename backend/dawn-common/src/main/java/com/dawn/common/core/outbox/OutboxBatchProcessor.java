package com.dawn.common.core.outbox;

import com.dawn.common.core.service.AuditLogService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
@RequiredArgsConstructor
@Slf4j
public class OutboxBatchProcessor {

    private static final int MAX_ATTEMPTS = 5;
    private static final Duration STALE_PROCESSING_TTL = Duration.ofMinutes(2);

    private final OutboxRepository outboxRepository;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;
    private final AuditLogService auditLogService;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    @Value("${app.outbox.publisher-confirm-timeout-ms:10000}")
    private long confirmTimeoutMs;

    /**
     * Claim-then-publish: holds DB connection/row locks only for short state-transition transactions,
     * keeping RabbitMQ network I/O completely outside any database transaction.
     */
    public void publishClaimedBatch() {
        List<Outbox> claimed = transactionTemplate.execute(status -> claimBatch());
        if (claimed == null || claimed.isEmpty()) {
            return;
        }

        List<Outbox> failedPermanently = new ArrayList<>();
        for (Outbox outbox : claimed) {
            try {
                JsonNode payload = objectMapper.readTree(outbox.getPayload());
                sendAndConfirm(outbox, payload);
                outbox.setStatus("SENT");
                log.debug("Outbox {} published for {} {}", outbox.getId(), outbox.getAggregateType(), outbox.getAggregateId());
            } catch (JsonProcessingException | RuntimeException e) {
                int nextAttempts = outbox.getAttempts() + 1;
                outbox.setAttempts(nextAttempts);
                outbox.setLastError(e.getMessage());
                if (nextAttempts >= MAX_ATTEMPTS) {
                    outbox.setStatus("FAILED");
                    failedPermanently.add(outbox);
                    log.error("Outbox {} permanently failed after {} attempts", outbox.getId(), nextAttempts, e);
                } else {
                    outbox.setStatus("PENDING");
                    log.warn("Outbox {} publish failed (attempt {}): {}", outbox.getId(), nextAttempts, e.getMessage());
                }
            }
        }

        transactionTemplate.executeWithoutResult(status -> persistBatchOutcomes(claimed, failedPermanently));
    }

    private List<Outbox> claimBatch() {
        Instant now = clock.instant();
        outboxRepository.reclaimStaleProcessing(now.minus(STALE_PROCESSING_TTL), now);
        List<Outbox> pending = outboxRepository.claimNextBatch("PENDING");
        if (pending.isEmpty()) {
            return List.of();
        }
        for (Outbox outbox : pending) {
            outbox.setStatus("PROCESSING");
        }
        return outboxRepository.saveAll(pending);
    }

    private void persistBatchOutcomes(List<Outbox> processed, List<Outbox> failedPermanently) {
        for (Outbox outbox : processed) {
            try {
                outboxRepository.save(outbox);
            } catch (ObjectOptimisticLockingFailureException e) {
                log.info("Outbox {} already updated by another publisher, skipping", outbox.getId());
            }
        }
        for (Outbox outbox : failedPermanently) {
            auditLogService.record("OUTBOX_FAILED", "OUTBOX", String.valueOf(outbox.getId()), null, null, "FAILED",
                    "aggregateType=" + outbox.getAggregateType() + ", aggregateId=" + outbox.getAggregateId()
                            + ", attempts=" + outbox.getAttempts(),
                    "FAILED", AuditLogService.clientIp(), null, null);
        }
    }

    private void sendAndConfirm(Outbox outbox, JsonNode payload) {
        CorrelationData correlationData = new CorrelationData();
        rabbitTemplate.convertAndSend(
                outbox.getExchange(), outbox.getRoutingKey(), payload, correlationData);
        try {
            CorrelationData.Confirm confirm = correlationData.getFuture()
                    .get(confirmTimeoutMs, TimeUnit.MILLISECONDS);
            if (!confirm.isAck()) {
                throw new AmqpException("RabbitMQ rejected outbox " + outbox.getId()
                        + " publish: " + confirm.getReason());
            }
            if (correlationData.getReturned() != null) {
                throw new AmqpException("RabbitMQ returned unroutable outbox " + outbox.getId()
                        + " publish");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AmqpException("Interrupted while waiting for RabbitMQ confirm", exception);
        } catch (ExecutionException | TimeoutException exception) {
            throw new AmqpException("No RabbitMQ publisher confirm for outbox " + outbox.getId(), exception);
        }
    }
}
