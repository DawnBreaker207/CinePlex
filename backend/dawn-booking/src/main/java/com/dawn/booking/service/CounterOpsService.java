package com.dawn.booking.service;

import com.dawn.booking.dto.response.BoxOfficeDayResponse;
import com.dawn.booking.dto.response.ReservationResponse;
import com.dawn.common.core.model.AuthenticatedUser;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface CounterOpsService {
    ReservationResponse collectTickets(String reservationCode, AuthenticatedUser staff);

    ReservationResponse lookupByCode(String code);

    List<ReservationResponse> searchByPhone(String phone);

    BoxOfficeDayResponse getBoxOfficeDay(LocalDate date);

    record ShowtimeCancelImpact(Long showtimeId, int confirmedOrders, int pendingOrders, BigDecimal totalPaidAmount) {}

    ShowtimeCancelImpact getShowtimeCancelImpact(Long showtimeId);
}
