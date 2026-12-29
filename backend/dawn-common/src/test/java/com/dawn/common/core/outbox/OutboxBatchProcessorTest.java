package com.dawn.common.core.outbox;

import com.dawn.common.core.outbox.Outbox;
import com.dawn.common.core.outbox.OutboxBatchProcessor;
import com.dawn.common.core.outbox.OutboxRepository;
import com.dawn.common.core.service.AuditLogService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("OutboxBatchProcessor")
class OutboxBatchProcessorTest {

    private static final Instant NOW = Instant.parse("2026-12-29T10:00:00Z");

    @Mock
    OutboxRepository outboxRepository;

    @Mock
    RabbitTemplate rabbitTemplate;

    @Mock
    AuditLogService auditLogService;

    @Mock
    TransactionTemplate transactionTemplate;

    OutboxBatchProcessor processor;

    @BeforeEach
    void setUp() {
        lenient().when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            TransactionCallback<?> callback = invocation.getArgument(0);
            return callback.doInTransaction(new SimpleTransactionStatus());
        });
        lenient().doAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            Consumer<org.springframework.transaction.TransactionStatus> action = invocation.getArgument(0);
            action.accept(new SimpleTransactionStatus());
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());

        lenient().when(outboxRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        processor = new OutboxBatchProcessor(
                outboxRepository,
                rabbitTemplate,
                new ObjectMapper(),
                auditLogService,
                transactionTemplate,
                Clock.fixed(NOW, ZoneOffset.UTC));
        ReflectionTestUtils.setField(processor, "confirmTimeoutMs", 1000L);
    }

    @Test
    @DisplayName("reclaims stale PROCESSING rows and marks confirmed outbox SENT")
    void publishPending_shouldReclaimClaimAndMarkSent() {
        Outbox outbox = outbox(1L, "{\"eventId\":\"EVT-1\",\"reservationCode\":\"RES-001\"}");
        when(outboxRepository.claimNextBatch("PENDING")).thenReturn(List.of(outbox));
        confirmPublishedMessage(true, null);

        processor.publishClaimedBatch();

        verify(outboxRepository).reclaimStaleProcessing(Instant.parse("2026-12-29T09:58:00Z"), NOW);
        verify(outboxRepository).saveAll(List.of(outbox));
        verify(rabbitTemplate).convertAndSend(eq("payment.exchange"), eq("payment.completed"),
                any(JsonNode.class), any(CorrelationData.class));
        verify(outboxRepository).save(outbox);
        verify(auditLogService, never()).record(eq("OUTBOX_PUBLISHED"), any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
        assertThat(outbox.getStatus()).isEqualTo("SENT");
    }

    @Test
    @DisplayName("negative publisher confirmation returns event to PENDING and increments attempts")
    void publishPending_nackShouldReturnToPendingAndIncrementAttempts() {
        Outbox outbox = outbox(2L, "{\"eventId\":\"EVT-2\"}");
        when(outboxRepository.claimNextBatch("PENDING")).thenReturn(List.of(outbox));
        confirmPublishedMessage(false, "broker rejected message");

        processor.publishClaimedBatch();

        assertThat(outbox.getStatus()).isEqualTo("PENDING");
        assertThat(outbox.getAttempts()).isEqualTo(1);
        assertThat(outbox.getLastError()).contains("broker rejected message");
        verify(outboxRepository).save(outbox);
        verify(auditLogService, never()).record(eq("OUTBOX_FAILED"), any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("reaching max attempts marks outbox FAILED and records audit log")
    void publishPending_maxAttemptsShouldMarkFailedAndAudit() {
        Outbox outbox = outbox(4L, "{\"eventId\":\"EVT-4\"}");
        outbox.setAttempts(4);
        when(outboxRepository.claimNextBatch("PENDING")).thenReturn(List.of(outbox));
        confirmPublishedMessage(false, "broker down");

        processor.publishClaimedBatch();

        assertThat(outbox.getStatus()).isEqualTo("FAILED");
        assertThat(outbox.getAttempts()).isEqualTo(5);
        assertThat(outbox.getLastError()).contains("broker down");
        verify(outboxRepository).save(outbox);
        verify(auditLogService).record(eq("OUTBOX_FAILED"), eq("OUTBOX"), eq("4"), any(), any(), eq("FAILED"),
                anyString(), eq("FAILED"), any(), any(), any());
    }

    @Test
    @DisplayName("optimistic lock conflict does not bump attempts")
    void publishPending_staleVersionShouldSkipWithoutBumpingAttempts() {
        Outbox outbox = outbox(3L, "{\"eventId\":\"EVT-3\"}");
        when(outboxRepository.claimNextBatch("PENDING")).thenReturn(List.of(outbox));
        confirmPublishedMessage(true, null);
        when(outboxRepository.save(outbox))
                .thenThrow(new ObjectOptimisticLockingFailureException(Outbox.class.getName(), 3L));

        assertThatCode(() -> processor.publishClaimedBatch()).doesNotThrowAnyException();

        assertThat(outbox.getAttempts()).isZero();
        assertThat(outbox.getStatus()).isEqualTo("SENT");
    }

    private Outbox outbox(Long id, String payload) {
        return Outbox.builder()
                .id(id)
                .aggregateType("payment")
                .aggregateId("RES-00" + id)
                .eventType("RESERVATION_CONFIRMED")
                .exchange("payment.exchange")
                .routingKey("payment.completed")
                .payload(payload)
                .build();
    }

    private void confirmPublishedMessage(boolean acknowledged, String reason) {
        doAnswer(invocation -> {
            CorrelationData correlationData = invocation.getArgument(3);
            correlationData.getFuture().complete(new CorrelationData.Confirm(acknowledged, reason));
            return null;
        }).when(rabbitTemplate).convertAndSend(
                anyString(), anyString(), any(JsonNode.class), any(CorrelationData.class));
    }
}
