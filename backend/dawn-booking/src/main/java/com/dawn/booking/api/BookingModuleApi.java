package com.dawn.booking.api;

import com.dawn.booking.dto.request.ReservationUserRequest;
import com.dawn.booking.dto.response.PaymentQuote;
import com.dawn.booking.dto.response.ReservationDetailResponse;
import com.dawn.booking.dto.response.SseDTO;
import com.dawn.booking.dto.response.UserReservationResponse;
import com.dawn.common.core.dto.response.ResponsePage;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

public interface BookingModuleApi {

    List<SseDTO> findLockedSeatsByShowtime(Long showtimeId);

    // Remaining hold seconds for a reservation code, null/<=0 means dead hold.
    Long getHoldTtlSeconds(String reservationCode);

    /**
     * Server-side price of a live hold owned by {@code userId}, frozen on the reservation.
     * The payment module charges exactly {@code finalAmount}; it never takes an amount from the client.
     * (dawn-booking never depends on dawn-payment: payment calls in, events come back.)
     */
    PaymentQuote quoteForPayment(String reservationCode, Long userId);

    Optional<ReservationDetailResponse> findReservationDetailByCode(String reservationCode);

    void cancelReservation(String reservationCode);

    void forceCancelReservation(String reservationCode);

    void markRefunded(String reservationCode);

    ResponsePage<UserReservationResponse> findReservationHistory(ReservationUserRequest request, Pageable pageable);

    List<String> findReservationCodesByUserId(Long userId);
}
