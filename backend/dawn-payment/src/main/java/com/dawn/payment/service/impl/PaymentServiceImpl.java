package com.dawn.payment.service.impl;

import com.dawn.booking.api.BookingModuleApi;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.PaymentStatus;
import com.dawn.common.core.constant.PermissionKey;
import com.dawn.common.core.exception.wrapper.PermissionDeniedException;
import com.dawn.common.core.outbox.OutboxRepository;
import com.dawn.common.core.service.AuditLogService;
import com.dawn.common.core.utils.SecurityUtils;
import com.dawn.identity.api.IdentityModuleApi;
import com.dawn.payment.dto.request.PaymentRequest;
import com.dawn.payment.dto.response.PaymentDetailDTO;
import com.dawn.payment.dto.response.PaymentHandlerResponse;
import com.dawn.payment.dto.response.PaymentRefundDTO;
import com.dawn.payment.dto.response.PaymentResponse;
import com.dawn.payment.handler.PaymentHandler;
import com.dawn.payment.repository.PaymentRepository;
import com.dawn.payment.service.PaymentService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Thin orchestrator delegating checkout, callback, and refund workflows to focused services.
 */
@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    private final List<PaymentHandler> handlers;
    private final PaymentRepository paymentRepository;
    private final OutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;
    private final IdentityModuleApi identityModuleApi;
    private final AuditLogService auditLogService;
    private final BookingModuleApi bookingApi;
    private final Clock clock;

    @Override
    public PaymentResponse createPayment(PaymentRequest req, String ip) {
        return checkoutService().createPayment(req, ip);
    }

    @Override
    @Transactional
    public PaymentHandlerResponse processCallback(String provider, Map<String, String> params) {
        return callbackService().processCallback(provider, params);
    }

    @Override
    public Boolean manualCheck(String provider, String id) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        var reservation = bookingApi.findReservationDetailByCode(id);
        if (reservation.isPresent()) {
            boolean allowed = Objects.equals(reservation.orElseThrow().getUserId(), currentUserId)
                    || identityModuleApi.isOwner(currentUserId)
                    || identityModuleApi.hasPermission(currentUserId, PermissionKey.FINANCE);
            if (!allowed) {
                throw new PermissionDeniedException(ErrorCode.PERMISSION_FORBIDDEN);
            }
        }
        return paymentRepository.findFirstByReservationIdOrderByCreatedAtDesc(id)
                .map(payment -> payment.getStatus() == PaymentStatus.PAID)
                .orElse(false);
    }

    @Override
    @Transactional
    public void markRefundPending(String reservationId) {
        refundSupport().markRefundPending(reservationId);
    }

    @Override
    @Transactional
    public void approveRefund(String reservationId) {
        refundSupport().approveRefund(reservationId);
    }

    @Override
    public List<PaymentRefundDTO> listRefundRequests() {
        return refundSupport().listRefundRequests();
    }

    @Override
    public List<PaymentRefundDTO> listFailedPayments() {
        return refundSupport().listFailedPayments();
    }

    @Override
    @Transactional
    public void rejectRefund(String reservationId) {
        refundSupport().rejectRefund(reservationId);
    }

    @Override
    public Optional<PaymentDetailDTO> findPaymentByReservationId(String reservationId) {
        return paymentRepository.findFirstByReservationIdOrderByCreatedAtDesc(reservationId)
                .map(p -> PaymentDetailDTO.builder()
                        .method(p.getMethod())
                        .status(p.getStatus())
                        .paymentIntentId(p.getPaymentIntentId())
                        .build());
    }

    @Override
    @Transactional
    public void recordCounterSalePayment(Long reservationPkId, String reservationCode, BigDecimal amount, String method, List<Long> seatIds) {
        checkoutService().recordCounterSalePayment(reservationPkId, reservationCode, amount, method, seatIds);
    }

    private PaymentCheckoutService checkoutService() {
        return new PaymentCheckoutService(handlers, paymentRepository, objectMapper, bookingApi, clock);
    }

    private PaymentCallbackService callbackService() {
        return new PaymentCallbackService(handlers, paymentRepository, outboxRepository, objectMapper, auditLogService, clock);
    }

    private PaymentRefundSupport refundSupport() {
        return new PaymentRefundSupport(paymentRepository, identityModuleApi, bookingApi, auditLogService);
    }
}
