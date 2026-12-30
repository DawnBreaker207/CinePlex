package com.dawn.payment.service.impl;

import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.PaymentMethod;
import com.dawn.common.core.constant.PaymentStatus;
import com.dawn.common.core.constant.RabbitMQConstants;
import com.dawn.common.core.dto.event.PaymentCompletedEvent;
import com.dawn.common.core.dto.event.PaymentFailedEvent;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.core.outbox.Outbox;
import com.dawn.common.core.outbox.OutboxRepository;
import com.dawn.common.core.service.AuditLogService;
import com.dawn.payment.dto.response.PaymentHandlerResponse;
import com.dawn.payment.handler.GatewayStatus;
import com.dawn.payment.handler.PaymentHandler;
import com.dawn.payment.model.Payment;
import com.dawn.payment.repository.PaymentRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Focused payment callback & IPN processor: signature verification, gateway status checks,
 * amount reconciliation, outbox event emission, and contradictory-callback auditing.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentCallbackService {

    private static final String OUTBOX_EVENT_COMPLETED = "RESERVATION_CONFIRMED";
    private static final String OUTBOX_EVENT_FAILED = "PAYMENT_FAILED";
    private static final String AGGREGATE_PAYMENT = "payment";

    private final List<PaymentHandler> handlers;
    private final PaymentRepository paymentRepository;
    private final OutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;
    private final AuditLogService auditLogService;
    private final Clock clock;

    PaymentHandlerResponse processCallback(String provider, Map<String, String> params) {
        PaymentHandler handler = findHandler(provider);
        String callbackRef = handler.getTxnRef(params);

        Payment existing = paymentRepository
                .findByTxnRef(callbackRef)
                .or(() -> paymentRepository.findFirstByReservationIdOrderByCreatedAtDesc(callbackRef))
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.PAYMENT_NOT_FOUND.format()));
        String reservationId = existing.getReservationId();

        log.info("Callback received from {} for reservation {}", provider, reservationId);

        if (!handler.verifySignature(params)) {
            log.warn("Invalid signature for callback of reservation {}", reservationId);
            return PaymentHandlerResponse.builder()
                    .reservationId(reservationId)
                    .success(false)
                    .message(ErrorCode.PAYMENT_INVALID_SIGNATURE.format())
                    .build();
        }

        GatewayStatus gatewayStatus = handler.getStatus(params);
        if (!PaymentStatus.PAID.equals(existing.getStatus()) && gatewayStatus != GatewayStatus.SUCCESS) {
            if (gatewayStatus == GatewayStatus.FAILED && PaymentStatus.PENDING.equals(existing.getStatus())) {
                existing.setStatus(PaymentStatus.FAILED);
                existing.setPaidAt(null);
                existing.setStatusReason("GATEWAY_DECLINED");
                existing.setCheckedAt(Instant.now(clock));
                paymentRepository.save(existing);
                enqueuePaymentFailed(reservationId, "GATEWAY_DECLINED");
            }
            return PaymentHandlerResponse.builder()
                    .reservationId(reservationId)
                    .success(false)
                    .message("Payment not successful")
                    .build();
        }

        if (PaymentStatus.PAID.equals(existing.getStatus())) {
            checkContradictoryCallback(handler, provider, params, existing, reservationId);
            return PaymentHandlerResponse.builder().reservationId(reservationId).success(true).build();
        }

        BigDecimal gatewayAmount = handler.getAmount(params);
        if (gatewayAmount != null && existing.getAmount().compareTo(gatewayAmount) != 0) {
            log.warn("Callback amount mismatch for reservation {}: gateway={}, ours={}",
                    reservationId, gatewayAmount, existing.getAmount());
            existing.setStatus(PaymentStatus.FAILED);
            existing.setPaidAt(null);
            existing.setStatusReason("AMOUNT_MISMATCH");
            existing.setLastError("gateway=" + gatewayAmount + ", expected=" + existing.getAmount());
            existing.setCheckedAt(Instant.now(clock));
            paymentRepository.save(existing);
            return PaymentHandlerResponse.builder()
                    .reservationId(reservationId)
                    .success(false)
                    .message(ErrorCode.PAYMENT_AMOUNT_MISMATCH.format())
                    .build();
        }

        try {
            existing.setStatus(PaymentStatus.PAID);
            existing.setMethod(resolveMethod(provider));
            existing.setGatewayTxnRef(handler.getGatewayTransactionNo(params));
            existing.setPaidAt(Instant.now(clock));
            paymentRepository.saveAndFlush(existing);

            PaymentCompletedEvent event = buildCompleteEvent(existing, provider);
            String payload = objectMapper.writeValueAsString(event);
            if (!outboxRepository.existsByEventTypeAndAggregateId(OUTBOX_EVENT_COMPLETED, reservationId)) {
                outboxRepository.save(Outbox.builder()
                        .aggregateType(AGGREGATE_PAYMENT)
                        .aggregateId(reservationId)
                        .eventType(OUTBOX_EVENT_COMPLETED)
                        .exchange(RabbitMQConstants.EXCHANGE_PAYMENT)
                        .routingKey(RabbitMQConstants.RK_PAYMENT_COMPLETED)
                        .payload(payload)
                        .build());
                log.info("Enqueued outbox event for reservation: {}, eventId: {}", reservationId, event.eventId());
            }
            auditLogService.record("PAYMENT_PAID", "PAYMENT", reservationId, null,
                    PaymentStatus.PENDING.name(), PaymentStatus.PAID.name(),
                    "provider=" + provider + ", txn=" + existing.getGatewayTxnRef(),
                    "SUCCESS", AuditLogService.clientIp(), null, null);
            return PaymentHandlerResponse.builder().reservationId(reservationId).success(true).build();
        } catch (JsonProcessingException | RuntimeException ex) {
            log.error("Failed to process callback for reservation: {}", reservationId, ex);
            existing.setStatus(PaymentStatus.FAILED);
            existing.setPaidAt(null);
            existing.setStatusReason("CALLBACK_FAILURE");
            existing.setLastError(ex.getMessage());
            existing.setCheckedAt(Instant.now(clock));
            paymentRepository.save(existing);
            enqueuePaymentFailed(reservationId, ex.getMessage());
            auditLogService.record("PAYMENT_FAILED", "PAYMENT", reservationId, null,
                    null, PaymentStatus.FAILED.name(), "provider=" + provider + ", reason=" + ex.getMessage(),
                    "FAILED", AuditLogService.clientIp(), null, null);
            return PaymentHandlerResponse.builder()
                    .reservationId(reservationId)
                    .success(false)
                    .message(ErrorCode.PAYMENT_INTERNAL_ERROR.format())
                    .build();
        }
    }

    private void enqueuePaymentFailed(String reservationId, String reason) {
        if (outboxRepository.existsByEventTypeAndAggregateId(OUTBOX_EVENT_FAILED, reservationId)) {
            return;
        }
        PaymentFailedEvent failedEvent = PaymentFailedEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .reservationCode(reservationId)
                .reason(reason)
                .failedAt(Instant.now(clock))
                .build();
        try {
            String failedPayload = objectMapper.writeValueAsString(failedEvent);
            outboxRepository.save(Outbox.builder()
                    .aggregateType(AGGREGATE_PAYMENT)
                    .aggregateId(reservationId)
                    .eventType(OUTBOX_EVENT_FAILED)
                    .exchange(RabbitMQConstants.EXCHANGE_PAYMENT)
                    .routingKey(RabbitMQConstants.RK_PAYMENT_FAILED)
                    .payload(failedPayload)
                    .build());
        } catch (JsonProcessingException je) {
            throw new IllegalStateException("Failed to serialize payment failed event", je);
        }
    }

    private void checkContradictoryCallback(PaymentHandler handler, String provider,
                                            Map<String, String> params, Payment existing, String reservationId) {
        try {
            BigDecimal gatewayAmount = handler.getAmount(params);
            String gatewayTxnRef = handler.getTxnRef(params);
            boolean amountDiffers = gatewayAmount != null && existing.getAmount().compareTo(gatewayAmount) != 0;
            boolean txnDiffers = gatewayTxnRef != null && !gatewayTxnRef.equals(existing.getGatewayTxnRef());
            if (amountDiffers || txnDiffers) {
                log.warn("Contradictory callback for PAID reservation {}: amount gateway={} ours={}, txn gateway={} ours={}",
                        reservationId, gatewayAmount, existing.getAmount(), gatewayTxnRef, existing.getGatewayTxnRef());
                auditLogService.record("PAYMENT_CALLBACK_CONFLICT", "PAYMENT", reservationId, null,
                        PaymentStatus.PAID.name(), PaymentStatus.PAID.name(),
                        "provider=" + provider + ", gatewayAmount=" + gatewayAmount + ", gatewayTxn=" + gatewayTxnRef,
                        "WARNING", AuditLogService.clientIp(), null, null);
            }
        } catch (RuntimeException e) {
            log.warn("Contradiction check failed for reservation {}", reservationId, e);
        }
    }

    private PaymentCompletedEvent buildCompleteEvent(Payment payment, String provider) {
        return PaymentCompletedEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .reservationCode(payment.getReservationId())
                .seatIds(parseSeatIds(payment.getSeatSnapshot()))
                .amount(payment.getAmount())
                .method(resolveMethod(provider))
                .paidAt(Instant.now(clock))
                .build();
    }

    private List<Long> parseSeatIds(String snapshot) {
        if (snapshot == null || snapshot.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(snapshot, new TypeReference<>() {
            });
        } catch (JsonProcessingException e) {
            log.warn("Failed to parse seat snapshot, reconciliation skipped: {}", e.getMessage());
            return null;
        }
    }

    private PaymentHandler findHandler(String provider) {
        return handlers.stream()
                .filter(h -> h.supports(provider))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.PROVIDER_NOT_SUPPORTED.format()));
    }

    private PaymentMethod resolveMethod(String provider) {
        if (provider == null) {
            return PaymentMethod.UNKNOWN;
        }
        try {
            return PaymentMethod.valueOf(provider.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return PaymentMethod.UNKNOWN;
        }
    }
}
