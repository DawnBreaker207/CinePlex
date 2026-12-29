package com.dawn.booking.service.impl;

import com.dawn.booking.dto.response.ReservationRedisDTO;
import com.dawn.booking.exception.BookingException;
import com.dawn.booking.helper.ReservationNotificationHelper;
import com.dawn.booking.model.Reservation;
import com.dawn.booking.model.ReservationChannel;
import com.dawn.booking.repository.ReservationRepository;
import com.dawn.booking.repository.TicketRepository;
import com.dawn.booking.service.ReservationQueryService;
import com.dawn.booking.service.ReservationRedisService;
import com.dawn.booking.service.ReservationStateMachine;
import com.dawn.booking.service.ReservationStateMachine.Action;
import com.dawn.booking.service.WaitlistService;
import com.dawn.catalog.api.CatalogModuleApi;
import com.dawn.cinema.api.CinemaModuleApi;
import com.dawn.cinema.dto.response.SeatResponse;
import com.dawn.common.core.annotation.AuditLog;
import com.dawn.common.core.aspect.AuditLogContext;
import com.dawn.common.core.constant.Constants;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.ReservationStatus;
import com.dawn.common.core.exception.wrapper.ReservationExpiredException;
import com.dawn.common.core.utils.AfterCommit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReservationCancellationService {

    private final ReservationRepository reservationRepository;
    private final ReservationRedisService redis;
    private final ReservationQueryService queryService;
    private final ReservationNotificationHelper notifications;
    private final TicketRepository ticketRepository;
    private final CinemaModuleApi cinemaApi;
    private final CatalogModuleApi catalogApi;
    private final WaitlistService waitlistService;

    @Transactional
    @AuditLog(action = "'RESERVATION_CANCELED'", entity = "'RESERVATION'", entityId = "#reservationCode",
            fromState = "#audit['fromState']", toState = "'CANCELED'", metadata = "'seats=' + #audit['seats']")
    public void cancelByCustomer(String reservationCode, Long userId) {
        queryService.assertOwnedBy(reservationCode, userId);
        reservationRepository.findByReservationCode(reservationCode)
                .filter(r -> r.getReservationStatus() == ReservationStatus.CONFIRMED)
                .ifPresent(r -> {
                    throw BookingException.permanent(ErrorCode.RESERVATION_INVALID_STATUS, HttpStatus.CONFLICT);
                });
        release(reservationCode, Action.CANCEL);
    }

    @Transactional
    @AuditLog(action = "'RESERVATION_CANCELED'", entity = "'RESERVATION'", entityId = "#reservationCode",
            fromState = "#audit['fromState']", toState = "'CANCELED'", metadata = "'seats=' + #audit['seats']")
    public void cancel(String reservationCode) {
        release(reservationCode, Action.CANCEL);
    }

    @Transactional
    @AuditLog(action = "'RESERVATION_EXPIRED'", entity = "'RESERVATION'", entityId = "#reservationCode",
            fromState = "#audit['fromState']", toState = "'EXPIRED'", metadata = "'seats=' + #audit['seats']")
    public void expire(String reservationCode) {
        release(reservationCode, Action.EXPIRE);
    }

    @Transactional
    @AuditLog(action = "'RESERVATION_FAILED'", entity = "'RESERVATION'", entityId = "#reservationCode",
            fromState = "#audit['fromState']", toState = "'FAILED'", metadata = "'seats=' + #audit['seats']")
    public void fail(String reservationCode) {
        release(reservationCode, Action.FAIL);
    }

    @Transactional
    @AuditLog(action = "'RESERVATION_FAILED'", entity = "'RESERVATION'", entityId = "#reservationCode",
            fromState = "#audit['fromState']", toState = "'FAILED'", metadata = "'seats=' + #audit['seats'] + ', refund requested'")
    public void failAndRequestRefund(String reservationCode) {
        release(reservationCode, Action.FAIL);
        // Same transaction as the release: the refund request cannot be lost or sent for a rollback.
        // The payment side only acts on a PAID row, so an unpaid reservation makes this a no-op there.
        notifications.requestRefund(reservationCode);
    }

    @Transactional
    @AuditLog(action = "'RESERVATION_CANCELED'", entity = "'RESERVATION'", entityId = "#reservationCode",
            fromState = "#audit['fromState']", toState = "'CANCELED'",
            metadata = "'force cancel, seats=' + #audit['seats']")
    public void forceCancel(String reservationCode) {
        Optional<Reservation> existing = reservationRepository.findByReservationCode(reservationCode);
        Reservation reservation = existing.orElse(null);
        if (reservation == null || reservation.getReservationStatus() == ReservationStatus.PENDING) {
            release(reservationCode, Action.CANCEL);
            return;
        }
        if (reservation.getReservationStatus() != ReservationStatus.CONFIRMED) {
            log.info("Reservation {} already {}, nothing to force-cancel", reservationCode, reservation.getReservationStatus());
            return;
        }
        AuditLogContext.set("fromState", ReservationStatus.CONFIRMED.name());

        List<Long> seatIds = cinemaApi.findSeatsByReservationId(reservation.getId()).stream()
                .map(SeatResponse::getId)
                .toList();
        // uk_ticket_seat_instance: stale tickets would make the next sale of these seats violate the unique key.
        ticketRepository.deleteAll(ticketRepository.findByReservationId(reservation.getId()));
        if (!seatIds.isEmpty()) {
            cinemaApi.unbookSeats(reservation.getId(), seatIds);
        }
        if (reservation.getVoucherCode() != null && !reservation.getVoucherCode().isBlank()) {
            catalogApi.releaseVoucherRedemption(reservation.getVoucherCode(), reservation.getUserId(), reservationCode);
        }
        reservation.setReservationStatus(ReservationStatus.CANCELED);
        reservation.setIsPaid(false);
        reservationRepository.save(reservation);

        if (reservation.getChannel() == ReservationChannel.ONLINE) {
            // Paid through a gateway: queue the refund in the same transaction as the cancel.
            // Counter sales were paid at the desk and are refunded there.
            notifications.requestRefund(reservationCode);
        }
        AuditLogContext.set("seats", seatIds);
        notifications.seatsChangedAfterCommit(
                reservation.getShowtimeId(), reservation.getUserId(), seatIds, Constants.SSE_SEAT_RELEASE);
        if (!seatIds.isEmpty()) {
            waitlistService.notifyWaitingForShowtime(reservation.getShowtimeId(), seatIds.size());
        }
        log.info("Force-canceled confirmed reservation {} ({} seats)", reservationCode, seatIds.size());
    }

    @Transactional
    @AuditLog(action = "'RESERVATION_REFUNDED'", entity = "'RESERVATION'", entityId = "#reservationCode",
            fromState = "#audit['fromState']", toState = "'REFUNDED'", metadata = "'refund approved'")
    public void markRefunded(String reservationCode) {
        reservationRepository.findByReservationCode(reservationCode).ifPresent(reservation -> {
            if (reservation.getReservationStatus() == ReservationStatus.REFUNDED) {
                return;
            }
            AuditLogContext.set("fromState", reservation.getReservationStatus().name());
            reservation.setReservationStatus(ReservationStatus.REFUNDED);
            reservation.setIsPaid(false);
            reservationRepository.save(reservation);
            log.info("Marked reservation {} as REFUNDED", reservationCode);
        });
    }

    /**
     * Releases an unpaid hold. A PENDING reservation never booked database seats (that happens in
     * confirm) and never redeemed a voucher, so only the Redis hold needs undoing - after commit.
     */
    private void release(String reservationCode, Action action) {
        Optional<Reservation> existing = reservationRepository.findByReservationCode(reservationCode);
        Reservation existingReservation = existing.orElse(null);
        if (existingReservation != null
                && !ReservationStateMachine.canTransition(existingReservation.getReservationStatus(), action)) {
            log.info("Reservation {} already {}, skipping {}", reservationCode,
                    existingReservation.getReservationStatus(), action);
            return;
        }
        ReservationRedisDTO hold = findHold(reservationCode);
        if (existing.isEmpty() && hold == null) {
            log.warn("Reservation {} unknown in DB and Redis, nothing to release", reservationCode);
            return;
        }
        AuditLogContext.set("fromState", existing.map(r -> r.getReservationStatus().name()).orElse(null));

        Reservation reservation = existingReservation != null
                ? existingReservation
                : newRow(hold, action.targetStatus());
        reservation.setReservationStatus(action.targetStatus());
        reservation.setIsPaid(false); // ck_reservation_paid_status: only CONFIRMED may be paid
        String idempotencyKey = hold != null
                ? hold.getIdempotencyKey()
                : reservation.getIdempotencyKey();
        reservation.setIdempotencyKey(null);
        reservationRepository.save(reservation);

        List<Long> seatIds = hold != null && hold.getSeatsIds() != null ? hold.getSeatsIds() : List.of();
        AuditLogContext.set("seats", seatIds);
        AfterCommit.run("drop hold " + reservationCode, () -> {
            if (!seatIds.isEmpty()) {
                redis.deleteSeatLocks(seatIds, reservationCode);
            }
            redis.deleteReservation(reservationCode);
            redis.deleteIdempotencyIndex(idempotencyKey);
        });
        notifications.seatsChangedAfterCommit(
                reservation.getShowtimeId(), reservation.getUserId(), seatIds, Constants.SSE_SEAT_RELEASE);
        log.info("Reservation {} released as {}", reservationCode, action.targetStatus());
    }

    private ReservationRedisDTO findHold(String reservationCode) {
        try {
            return redis.getReservationSession(reservationCode);
        } catch (ReservationExpiredException e) {
            return null;
        }
    }

    private static Reservation newRow(ReservationRedisDTO hold, ReservationStatus status) {
        return Reservation.builder()
                .reservationCode(hold.getId())
                .userId(hold.getUserId())
                .showtimeId(hold.getShowtimeId())
                .idempotencyKey(hold.getIdempotencyKey())
                .channel(ReservationChannel.ONLINE)
                .reservationStatus(status)
                .totalAmount(BigDecimal.ZERO)
                .voucherCode(hold.getVoucherCode())
                .isDeleted(false)
                .build();
    }
}
