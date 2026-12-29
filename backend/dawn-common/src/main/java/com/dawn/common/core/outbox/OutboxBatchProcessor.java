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
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
@RequiredArgsConstructor
@Slf4j
public class OutboxBatchProcessor {

    private static final int MAX_ATTEMPTS = 5;

    private final OutboxRepository outboxRepository;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;
    private final AuditLogService auditLogService;

    @Value("${app.outbox.publisher-confirm-timeout-ms:10000}")
    private long confirmTimeoutMs;

    @Transactional
    public void publishClaimedBatch() {
        List<Outbox> pending = outboxRepository.claimNextBatch("PENDING");
        for (Outbox outbox : pending) {
            try {
                JsonNode payload = objectMapper.readTree(outbox.getPayload());
                sendAndConfirm(outbox, payload);
                outbox.setStatus("SENT");
                outboxRepository.save(outbox);
                auditLogService.record("OUTBOX_PUBLISHED", "OUTBOX", String.valueOf(outbox.getId()), null, null, "SENT",
                        "aggregateType=" + outbox.getAggregateType() + ", aggregateId=" + outbox.getAggregateId(),
                        "SUCCESS", AuditLogService.clientIp(), null, null);
                log.info("Outbox {} published for {} {}", outbox.getId(), outbox.getAggregateType(), outbox.getAggregateId());
            } catch (ObjectOptimisticLockingFailureException e) {
                log.info("Outbox {} already claimed by another publisher, skipping", outbox.getId());
            } catch (JsonProcessingException | RuntimeException e) {
                outbox.setAttempts(outbox.getAttempts() + 1);
                outbox.setLastError(e.getMessage());
                if (outbox.getAttempts() >= MAX_ATTEMPTS) {
                    outbox.setStatus("FAILED");
                    auditLogService.record("OUTBOX_FAILED", "OUTBOX", String.valueOf(outbox.getId()), null, null, "FAILED",
                            "aggregateType=" + outbox.getAggregateType() + ", aggregateId=" + outbox.getAggregateId()
                                    + ", attempts=" + outbox.getAttempts(),
                            "FAILED", AuditLogService.clientIp(), null, null);
                    log.error("Outbox {} permanently failed after {} attempts", outbox.getId(), outbox.getAttempts(), e);
                } else {
                    log.warn("Outbox {} publish failed (attempt {}): {}", outbox.getId(), outbox.getAttempts(), e.getMessage());
                }
                outboxRepository.save(outbox);
            }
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
