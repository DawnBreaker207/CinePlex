package com.dawn.booking.service;

import com.dawn.booking.dto.request.ReservationCombosRequest;
import com.dawn.booking.dto.response.ComboResponse;
import com.dawn.booking.dto.response.ReservationComboSummary;

import java.util.List;

public interface ComboService {
    List<ComboResponse> listActive();

    ReservationComboSummary getForReservation(String reservationCode);

    ReservationComboSummary replaceForReservation(String reservationCode, Long userId, ReservationCombosRequest request);
}
