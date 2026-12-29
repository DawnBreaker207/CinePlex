package com.dawn.booking.helper;

import com.dawn.booking.combo.dto.request.CounterComboOrderRequest;
import com.dawn.booking.combo.dto.response.ComboOrderResponse;
import com.dawn.booking.combo.service.ComboOrderService;
import com.dawn.booking.dto.response.ReservationResponse;
import com.dawn.booking.model.Reservation;
import com.dawn.cinema.dto.response.SeatResponse;
import com.dawn.cinema.dto.response.ShowtimeResponse;
import com.dawn.common.core.constant.Constants;
import com.dawn.common.core.model.AuthenticatedUser;
import com.dawn.common.core.service.CounterSalePaymentRecorder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

@Component
@RequiredArgsConstructor
public class CounterSaleSupport {

    private final ReservationViewAssembler assembler;
    private final ReservationNotificationHelper notifications;
    private final ComboOrderService comboOrderService;
    private final CounterSalePaymentRecorder paymentRecorder;

    public void recordPayment(Long reservationPkId, String reservationCode, BigDecimal total, String method, List<Long> seatIds) {
        paymentRecorder.recordCounterSalePayment(reservationPkId, reservationCode, total, method, seatIds);
    }

    public ComboOrderResponse sellCombosIfPresent(
            List<CounterComboOrderRequest.Item> items,
            String paymentMethod,
            String customerName,
            String reservationCode,
            AuthenticatedUser staff
    ) {
        if (items == null || items.isEmpty()) {
            return null;
        }
        return comboOrderService.counterSell(
                new CounterComboOrderRequest(items, normalizeComboPayMethod(paymentMethod), customerName, reservationCode),
                staff);
    }

    public void notifyAfterCommit(Long showtimeId, Long staffId, List<Long> seatIds, String reservationCode) {
        notifications.seatsChangedAfterCommit(showtimeId, staffId, seatIds, Constants.SSE_SEAT_BOOKED);
        notifications.dashboardRefreshAfterCommit(reservationCode);
    }

    public ReservationResponse toResponse(Reservation reservation, ShowtimeResponse showtime, List<SeatResponse> seats) {
        return assembler.toResponse(reservation, showtime, seats);
    }

    private static String normalizeComboPayMethod(String payMethod) {
        if (payMethod == null || payMethod.isBlank()) {
            return "CASH";
        }
        String upper = payMethod.trim().toUpperCase(Locale.ROOT);
        if (upper.startsWith("CARD")) {
            return "CARD";
        }
        if ("BANK_TRANSFER".equals(upper)) {
            return "TRANSFER";
        }
        return upper;
    }
}
