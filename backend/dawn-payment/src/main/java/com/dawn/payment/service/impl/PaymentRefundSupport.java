package com.dawn.payment.service.impl;

import com.dawn.booking.api.BookingModuleApi;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.PermissionKey;
import com.dawn.common.core.exception.wrapper.InvalidRequestException;
import com.dawn.common.core.exception.wrapper.PermissionDeniedException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.core.service.AuditLogService;
import com.dawn.common.core.utils.SecurityUtils;
import com.dawn.identity.api.IdentityModuleApi;
import com.dawn.common.core.constant.PaymentStatus;
import com.dawn.payment.dto.response.PaymentRefundDTO;
import com.dawn.payment.model.Payment;
import com.dawn.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Package-private helper isolating refund approval/rejection and finance queue queries
 * from core payment initiation & gateway callback processing in {@link PaymentServiceImpl}.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentRefundSupport {

    private final PaymentRepository paymentRepository;
    private final IdentityModuleApi identityModuleApi;
    private final BookingModuleApi bookingApi;
    private final AuditLogService auditLogService;

    void markRefundPending(String reservationId) {
        paymentRepository.findFirstByReservationIdOrderByCreatedAtDesc(reservationId).ifPresent(payment -> {
            if (PaymentStatus.PAID.equals(payment.getStatus())) {
                payment.setStatus(PaymentStatus.REFUND_PENDING);
                paymentRepository.save(payment);
                log.info("Payment marked REFUND_PENDING for reservation {}", reservationId);
            }
        });
    }

    void approveRefund(String reservationId) {
        Long approverId = requireFinancePermission();
        Payment payment = findPaymentOrThrow(reservationId);
        if (payment.getStatus() != PaymentStatus.REFUND_PENDING) {
            throw new InvalidRequestException(ErrorCode.INVALID_STATE_TRANSITION,
                    payment.getStatus(), PaymentStatus.REFUNDED);
        }
        payment.setStatus(PaymentStatus.REFUNDED);
        paymentRepository.save(payment);
        bookingApi.markRefunded(reservationId);
        auditLogService.record("REFUND_APPROVED", "PAYMENT", reservationId, null,
                PaymentStatus.REFUND_PENDING.name(), PaymentStatus.REFUNDED.name(),
                "approver=" + approverId, "SUCCESS", AuditLogService.clientIp(), null, null);
    }

    void rejectRefund(String reservationId) {
        Long approverId = requireFinancePermission();
        Payment payment = findPaymentOrThrow(reservationId);
        if (payment.getStatus() != PaymentStatus.REFUND_PENDING) {
            throw new InvalidRequestException(ErrorCode.INVALID_STATE_TRANSITION,
                    payment.getStatus(), PaymentStatus.PAID);
        }
        payment.setStatus(PaymentStatus.PAID);
        paymentRepository.save(payment);
        auditLogService.record("REFUND_REJECTED", "PAYMENT", reservationId, null,
                PaymentStatus.REFUND_PENDING.name(), PaymentStatus.PAID.name(),
                "approver=" + approverId, "SUCCESS", AuditLogService.clientIp(), null, null);
    }

    List<PaymentRefundDTO> listRefundRequests() {
        requireFinancePermission();
        return paymentRepository.findAllByStatusOrderByCreatedAtDesc(PaymentStatus.REFUND_PENDING).stream()
                .map(this::toQueueDTO)
                .toList();
    }

    List<PaymentRefundDTO> listFailedPayments() {
        requireFinancePermission();
        return paymentRepository.findAllByStatusOrderByCreatedAtDesc(PaymentStatus.FAILED).stream()
                .map(this::toQueueDTO)
                .toList();
    }

    private Long requireFinancePermission() {
        Long currentId = SecurityUtils.getCurrentUserId();
        if (!identityModuleApi.isOwner(currentId)
                && !identityModuleApi.hasPermission(currentId, PermissionKey.FINANCE)) {
            throw new PermissionDeniedException(ErrorCode.PERMISSION_NOT_ENOUGH);
        }
        return currentId;
    }

    private Payment findPaymentOrThrow(String reservationId) {
        return paymentRepository.findFirstByReservationIdOrderByCreatedAtDesc(reservationId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.PAYMENT_NOT_FOUND.format()));
    }

    private PaymentRefundDTO toQueueDTO(Payment p) {
        return PaymentRefundDTO.builder()
                .reservationId(p.getReservationId())
                .amount(p.getAmount())
                .method(p.getMethod())
                .status(p.getStatus())
                .statusReason(p.getStatusReason())
                .paidAt(p.getPaidAt())
                .createdAt(p.getCreatedAt())
                .build();
    }
}
