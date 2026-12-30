package com.dawn.booking.service;

import com.dawn.booking.dto.request.ReservationFilterRequest;
import com.dawn.booking.dto.request.ReservationUserRequest;
import com.dawn.booking.dto.response.ReservationDetailResponse;
import com.dawn.booking.dto.response.ReservationResponse;
import com.dawn.booking.dto.response.UserReservationResponse;
import com.dawn.common.core.dto.response.ResponsePage;
import org.springframework.data.domain.Pageable;

import java.util.Optional;

/** Read side of reservations. Never mutates state. */
public interface ReservationQueryService {

    ResponsePage<ReservationResponse> findAll(ReservationFilterRequest req, Pageable pageable);

    ReservationResponse findByCode(String reservationCode);

    Optional<ReservationDetailResponse> findDetailByCode(String reservationCode);

    ResponsePage<UserReservationResponse> findByUser(ReservationUserRequest request, Pageable pageable);

    /**
     * Throws unless {@code userId} owns the reservation (live hold in Redis, or persisted row).
     * Reservation codes appear in URLs and emails, so they must never act as a bearer token.
     */
    void assertOwnedBy(String reservationCode, Long userId);
}
