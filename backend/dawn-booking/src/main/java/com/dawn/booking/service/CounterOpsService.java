package com.dawn.booking.service;

import com.dawn.booking.dto.response.BoxOfficeDayResponse;
import com.dawn.booking.dto.response.ReservationResponse;
import com.dawn.common.core.model.AuthenticatedUser;

import java.time.LocalDate;

public interface CounterOpsService {
    ReservationResponse collectTickets(String reservationCode, AuthenticatedUser staff);

    ReservationResponse lookupByCode(String code);

    BoxOfficeDayResponse getBoxOfficeDay(LocalDate date);
}
