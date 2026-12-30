package com.dawn.booking.combo.service;

import com.dawn.booking.combo.dto.request.AdminComboRequest;
import com.dawn.booking.combo.dto.request.ReservationCombosRequest;
import com.dawn.booking.combo.dto.response.AdminComboResponse;
import com.dawn.booking.combo.dto.response.ComboResponse;
import com.dawn.booking.combo.dto.response.ReservationComboSummary;

import java.util.List;

public interface ComboService {
    List<ComboResponse> listActive();

    List<AdminComboResponse> listAllAdmin();

    AdminComboResponse create(AdminComboRequest request);

    AdminComboResponse update(Long id, AdminComboRequest request);

    AdminComboResponse updateStatus(Long id, boolean active);

    ReservationComboSummary getForReservation(String reservationCode);

    ReservationComboSummary replaceForReservation(String reservationCode, Long userId, ReservationCombosRequest request);
}
