package com.dawn.payment.service;

import com.dawn.booking.api.BookingModuleApi;
import com.dawn.payment.dto.response.PaymentTransactionDto;
import com.dawn.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class PaymentHistoryService {

    private final BookingModuleApi bookingApi;
    private final PaymentRepository paymentRepository;

    @Transactional(readOnly = true)
    public List<PaymentTransactionDto> listForUser(Long userId) {
        List<String> codes = bookingApi.findReservationCodesByUserId(userId);
        if (codes.isEmpty()) {
            return List.of();
        }
        return paymentRepository.findByReservationIdInOrderByCreatedAtDesc(codes).stream()
                .map(p -> new PaymentTransactionDto(
                        p.getTxnRef(),
                        p.getReservationId(),
                        p.getAmount(),
                        p.getMethod().name(),
                        p.getStatus().name(),
                        p.getPaidAt(),
                        p.getCreatedAt()))
                .toList();
    }
}
