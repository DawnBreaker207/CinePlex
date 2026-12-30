package com.dawn.payment.service.impl;

import com.dawn.booking.api.BookingModuleApi;
import com.dawn.booking.dto.response.PaymentQuote;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.PaymentMethod;
import com.dawn.common.core.constant.PaymentStatus;
import com.dawn.common.core.exception.ApiException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.core.utils.SecurityUtils;
import com.dawn.payment.dto.request.PaymentRequest;
import com.dawn.payment.dto.response.PaymentResponse;
import com.dawn.payment.handler.CheckoutRequest;
import com.dawn.payment.handler.PaymentHandler;
import com.dawn.payment.model.Payment;
import com.dawn.payment.repository.PaymentRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Focused payment checkout coordinator: server-side quote check, hold TTL guard,
 * idempotent open-attempt reuse, gateway URL creation, and counter-sale recording.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentCheckoutService {

    private final List<PaymentHandler> handlers;
    private final PaymentRepository paymentRepository;
    private final ObjectMapper objectMapper;
    private final BookingModuleApi bookingApi;
    private final Clock clock;

    PaymentResponse createPayment(PaymentRequest req, String ip) {
        PaymentQuote quote = bookingApi.quoteForPayment(req.getReservationId(), SecurityUtils.getCurrentUserId());
        req.setAmount(quote.finalAmount().intValueExact());
        req.setSeatIds(quote.seatIds());

        Long holdTtl = bookingApi.getHoldTtlSeconds(req.getReservationId());
        if (holdTtl == null || holdTtl <= 0) {
            log.warn("Payment refused for reservation {}: hold already expired", req.getReservationId());
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.RESERVATION_EXPIRED.format());
        }

        Optional<Payment> open = paymentRepository.findFirstByReservationIdOrderByCreatedAtDesc(req.getReservationId());
        if (open.isPresent()) {
            Payment existing = open.orElseThrow();
            if (PaymentStatus.PAID.equals(existing.getStatus())) {
                throw new ApiException(HttpStatus.CONFLICT, ErrorCode.PAYMENT_COMPLETE.format());
            }
            if (PaymentStatus.PENDING.equals(existing.getStatus())) {
                PaymentHandler handler = findHandler(req.getPaymentType());
                String ref = existing.getTxnRef() != null ? existing.getTxnRef() : existing.getGatewayTxnRef();
                String url = handler.createPaymentUrl(new CheckoutRequest(ref, req.getReservationId(), req.getAmount(), ip));
                log.info("Reusing open payment row {} for reservation {}", existing.getId(), req.getReservationId());
                return PaymentResponse.builder().code("ok").message("success").paymentUrl(url).build();
            }
        }

        PaymentHandler handler = findHandler(req.getPaymentType());
        String txnRef = generateUniqueTxnRef();
        String url = handler.createPaymentUrl(new CheckoutRequest(txnRef, req.getReservationId(), req.getAmount(), ip));
        Payment payment = Payment.builder()
                .reservationId(req.getReservationId())
                .reservationPkId(quote.reservationId())
                .amount(BigDecimal.valueOf(req.getAmount()))
                .method(resolveMethod(req.getPaymentType()))
                .status(PaymentStatus.PENDING)
                .paymentIntentId(req.getReservationId())
                .txnRef(txnRef)
                .seatSnapshot(serializeSeatIds(req.getSeatIds()))
                .createdAt(Instant.now(clock))
                .build();
        paymentRepository.save(payment);
        return PaymentResponse.builder().code("ok").message("success").paymentUrl(url).build();
    }

    void recordCounterSalePayment(Long reservationPkId, String reservationCode, BigDecimal amount, String method, List<Long> seatIds) {
        PaymentMethod resolvedMethod = PaymentMethod.CASH;
        if (method != null && !method.isBlank()) {
            try {
                resolvedMethod = PaymentMethod.valueOf(method.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                log.warn("Unknown counter payment method '{}', defaulting to CASH", method);
            }
        }
        String txnRef = "CT-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
        String snapshot = "[]";
        if (seatIds != null) {
            try {
                snapshot = objectMapper.writeValueAsString(seatIds);
            } catch (JsonProcessingException e) {
                log.warn("Failed to serialize counter sale seat snapshot for {}", reservationCode, e);
            }
        }
        paymentRepository.save(Payment.builder()
                .reservationId(reservationCode)
                .reservationPkId(reservationPkId)
                .paymentIntentId(txnRef)
                .txnRef(txnRef)
                .amount(amount)
                .method(resolvedMethod)
                .status(PaymentStatus.PAID)
                .paidAt(Instant.now(clock))
                .seatSnapshot(snapshot)
                .build());
    }

    PaymentHandler findHandler(String provider) {
        return handlers.stream()
                .filter(h -> h.supports(provider))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.PROVIDER_NOT_SUPPORTED.format()));
    }

    PaymentMethod resolveMethod(String provider) {
        if (provider == null) {
            return PaymentMethod.UNKNOWN;
        }
        String normalized = provider.trim().toUpperCase();
        try {
            return PaymentMethod.valueOf(normalized);
        } catch (IllegalArgumentException e) {
            log.warn("Unknown provider: {}. Default to UNKNOWN", normalized);
            return PaymentMethod.UNKNOWN;
        }
    }

    private String generateUniqueTxnRef() {
        String txnRef;
        do {
            txnRef = "CP" + clock.instant().toEpochMilli() + "-" + UUID.randomUUID().toString().substring(0, 8);
        } while (paymentRepository.findByTxnRef(txnRef).isPresent());
        return txnRef;
    }

    private String serializeSeatIds(List<Long> seatIds) {
        if (seatIds == null || seatIds.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(seatIds);
        } catch (JsonProcessingException e) {
            log.warn("Failed to serialize seat snapshot, reconciliation skipped: {}", e.getMessage());
            return null;
        }
    }
}
