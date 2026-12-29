package com.dawn.common.core.service;

import java.math.BigDecimal;
import java.util.List;

public interface CounterSalePaymentRecorder {

    void recordCounterSalePayment(String reservationCode, BigDecimal amount, String method, List<Long> seatIds);
}
