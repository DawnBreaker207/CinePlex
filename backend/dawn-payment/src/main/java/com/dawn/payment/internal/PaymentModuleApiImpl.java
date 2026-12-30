package com.dawn.payment.internal;

import com.dawn.common.core.service.CounterSalePaymentRecorder;
import com.dawn.payment.api.PaymentModuleApi;
import com.dawn.payment.dto.response.PaymentDetailDTO;
import com.dawn.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PaymentModuleApiImpl implements PaymentModuleApi, CounterSalePaymentRecorder {

    private final PaymentService paymentService;

    @Override
    public Optional<PaymentDetailDTO> findPaymentByReservationId(String reservationId) {
        return paymentService.findPaymentByReservationId(reservationId);
    }

    @Override
    public void recordCounterSalePayment(Long reservationPkId, String reservationCode, BigDecimal amount, String method, List<Long> seatIds) {
        paymentService.recordCounterSalePayment(reservationPkId, reservationCode, amount, method, seatIds);
    }
}
