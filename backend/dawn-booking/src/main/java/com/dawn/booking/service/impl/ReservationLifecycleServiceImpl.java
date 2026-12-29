package com.dawn.booking.service.impl;

import com.dawn.booking.dto.response.PaymentQuote;
import com.dawn.booking.dto.response.ReservationRedisDTO;
import com.dawn.booking.dto.response.ReservationResponse;
import com.dawn.booking.exception.BookingException;
import com.dawn.booking.helper.ReservationNotificationHelper;
import com.dawn.booking.helper.ReservationViewAssembler;
import com.dawn.booking.model.Reservation;
import com.dawn.booking.model.ReservationChannel;
import com.dawn.booking.combo.repository.ReservationComboRepository;
import com.dawn.booking.repository.ReservationRepository;
import com.dawn.booking.service.LoyaltyService;
import com.dawn.booking.service.ReservationLifecycleService;
import com.dawn.booking.service.ReservationRedisService;
import com.dawn.booking.service.ReservationStateMachine;
import com.dawn.booking.service.ReservationStateMachine.Action;
import com.dawn.booking.service.TicketService;
import com.dawn.catalog.api.CatalogModuleApi;
import com.dawn.catalog.dto.response.VoucherCalculation;
import com.dawn.cinema.api.CinemaModuleApi;
import com.dawn.cinema.dto.response.SeatResponse;
import com.dawn.cinema.dto.response.ShowtimeResponse;
import com.dawn.common.core.annotation.AuditLog;
import com.dawn.common.core.aspect.AuditLogContext;
import com.dawn.common.core.constant.Constants;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.ReservationStatus;
import com.dawn.common.core.constant.ShowtimeStatus;
import com.dawn.common.core.exception.ApiException;
import com.dawn.common.core.exception.wrapper.PermissionDeniedException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.core.utils.AfterCommit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReservationLifecycleServiceImpl implements ReservationLifecycleService {

    private final ReservationRepository reservationRepository;
    private final ReservationRedisService redis;
    private final ReservationNotificationHelper notifications;
    private final ReservationViewAssembler assembler;
    private final TicketService ticketService;
    private final ReservationComboRepository comboRepository;
    private final CinemaModuleApi cinemaApi;
    private final CatalogModuleApi catalogApi;
    private final ReservationCancellationService cancellationService;
    private final LoyaltyService loyaltyService;
    private final Clock clock;

    // ------------------------------------------------------------------ pricing

    @Override
    @Transactional
    public PaymentQuote quoteForPayment(String reservationCode, Long userId) {
        Long ttl = redis.getReservationTtl(reservationCode);
        if (ttl == null || ttl <= 0) {
            // Laptop sleep / expired TTL: never send the customer to pay for a dead hold.
            throw BookingException.permanent(ErrorCode.RESERVATION_EXPIRED, HttpStatus.CONFLICT);
        }
        ReservationRedisDTO hold = redis.getReservationSession(reservationCode);
        if (!Objects.equals(hold.getUserId(), userId)) {
            throw new PermissionDeniedException(ErrorCode.PERMISSION_FORBIDDEN);
        }
        List<Long> seatIds = requireSeats(hold);
        redis.validateSeatLocks(reservationCode, seatIds);
        ShowtimeResponse showtime = cinemaApi.findShowtimeById(hold.getShowtimeId());
        if (ShowtimeStatus.CANCELED.name().equals(showtime.getStatus())) {
            throw BookingException.permanent(ErrorCode.SHOWTIME_CANCELED, HttpStatus.CONFLICT);
        }
        if (showtime.getShowDate() != null
                && showtime.getShowTime() != null
                && LocalDateTime.of(showtime.getShowDate(), showtime.getShowTime())
                        .isBefore(LocalDateTime.now(clock).plusMinutes(Constants.ONLINE_BOOKING_CUTOFF_MINUTES))) {
            throw BookingException.permanent(ErrorCode.RESERVATION_PAST_SHOWTIME, HttpStatus.CONFLICT);
        }
        Reservation reservation = reservationRepository.findByReservationCode(reservationCode)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.RESERVATION_NOT_FOUND.format()));
        if (reservation.getReservationStatus() != ReservationStatus.PENDING) {
            throw BookingException.permanent(ErrorCode.RESERVATION_INVALID_STATUS, HttpStatus.CONFLICT);
        }

        Price price = price(hold, seatIds, reservation.getId());
        price.applyTo(reservation, hold.getVoucherCode());
        reservationRepository.save(reservation);

        return PaymentQuote.builder()
                .reservationId(reservation.getId())
                .reservationCode(reservationCode)
                .userId(userId)
                .seatIds(seatIds)
                .originalAmount(price.original())
                .discountAmount(price.discount())
                .finalAmount(price.total())
                .voucherCode(hold.getVoucherCode())
                .build();
    }

    // ------------------------------------------------------------------ confirm

    @Override
    @Transactional
    @AuditLog(action = "'RESERVATION_CONFIRMED'", entity = "'RESERVATION'", entityId = "#reservationCode",
            fromState = "'PENDING'", toState = "'CONFIRMED'",
            metadata = "'showtimeId=' + #audit['showtimeId'] + ', seats=' + #audit['seats'] + ', total=' + #audit['total']"
                    + " + ', voucherOverRedeemed=' + #audit['voucherOverRedeemed']")
    public ReservationResponse confirm(String reservationCode, BigDecimal paidAmount) {
        Optional<Reservation> existing = reservationRepository.findByReservationCode(reservationCode);
        Reservation existingReservation = existing.orElse(null);
        if (existingReservation != null) {
            ReservationStatus status = existingReservation.getReservationStatus();
            if (status == ReservationStatus.CONFIRMED) {
                log.info("Reservation {} already confirmed, returning it", reservationCode);
                return assembler.toResponse(existingReservation);
            }
            if (!ReservationStateMachine.canTransition(status, Action.CONFIRM)) {
                throw BookingException.permanent(ErrorCode.RESERVATION_INVALID_STATUS, HttpStatus.CONFLICT);
            }
        }

        if (!redis.tryAcquireProcessingLock(reservationCode)) {
            throw BookingException.retryable(ErrorCode.RESERVATION_PROCESSING, HttpStatus.CONFLICT);
        }
        // Held until the transaction ends: releasing it before commit let a second confirm in.
        AfterCommit.always("release processing lock " + reservationCode,
                () -> redis.releaseProcessingLock(reservationCode));

        ReservationRedisDTO hold = redis.getReservationSession(reservationCode);
        List<Long> seatIds = requireSeats(hold);
        redis.validateSeatLocks(reservationCode, seatIds);
        List<SeatResponse> seats = cinemaApi.findSeatsByIdWithLock(seatIds);
        if (seats.size() != seatIds.size()) {
            throw BookingException.permanent(ErrorCode.RESERVATION_SEATS_NOT_FOUND_DB, HttpStatus.CONFLICT);
        }
        ShowtimeResponse showtime = cinemaApi.findShowtimeById(hold.getShowtimeId());
        if (ShowtimeStatus.CANCELED.name().equals(showtime.getStatus())) {
            throw BookingException.permanent(ErrorCode.SHOWTIME_CANCELED, HttpStatus.CONFLICT);
        }

        Reservation reservation = existing.orElseGet(() -> reservationRepository.save(newRow(hold, ReservationStatus.PENDING)));
        if (!isQuoted(reservation)) {
            // Paid through a client that never asked for a quote: price it now, strictly.
            try {
                price(hold, seatIds, reservation.getId()).applyTo(reservation, hold.getVoucherCode());
            } catch (ApiException e) {
                throw BookingException.permanent(
                        e.getErrorCode() != null ? e.getErrorCode() : ErrorCode.RESERVATION_INVALID_DATA, HttpStatus.CONFLICT);
            }
        }
        if (paidAmount != null && reservation.getTotalAmount().compareTo(paidAmount) != 0) {
            log.error("Reservation {} paid {} but was quoted {}", reservationCode, paidAmount, reservation.getTotalAmount());
            throw BookingException.permanent(ErrorCode.PAYMENT_AMOUNT_MISMATCH, HttpStatus.CONFLICT);
        }

        // Atomic CAS in the cinema module; a partial booking rolls back with this transaction.
        int booked = cinemaApi.bookSeats(showtime.getId(), seatIds, reservation.getId());
        if (booked != seatIds.size()) {
            throw BookingException.permanent(ErrorCode.SEAT_UNAVAILABLE, HttpStatus.CONFLICT);
        }

        redeemVoucher(reservation);

        reservation.setReservationStatus(ReservationStatus.CONFIRMED);
        reservation.setIsPaid(true);
        Reservation confirmed = reservationRepository.saveAndFlush(reservation);
        ticketService.createTickets(confirmed, seats);
        loyaltyService.earnForReservation(confirmed.getUserId(), confirmed.getTotalAmount(), confirmed.getReservationCode());

        AfterCommit.run("release hold " + reservationCode, () -> redis.cleanupRedisLocks(reservationCode, seats));
        notifications.seatsChangedAfterCommit(
                showtime.getId(), reservation.getUserId(), seatIds, Constants.SSE_SEAT_BOOKED);
        notifications.bookingCompletedAfterCommit(confirmed, showtime, seats);

        AuditLogContext.set("showtimeId", showtime.getId());
        AuditLogContext.set("seats", seatIds);
        AuditLogContext.set("total", confirmed.getTotalAmount());
        log.info("Confirmed reservation {} with {} seats", reservationCode, seats.size());
        return assembler.toResponse(confirmed, showtime, seats);
    }

    private void redeemVoucher(Reservation reservation) {
        String code = reservation.getVoucherCode();
        if (code == null || code.isBlank()) {
            return;
        }
        if (!catalogApi.tryRedeemVoucher(code, reservation.getUserId(), reservation.getReservationCode())) {
            // The customer already paid the discounted price. Refunding a paid booking over our
            // own stock accounting is worse than honoring it, so honor it and leave a trace.
            log.error("Voucher {} over-redeemed by paid reservation {}", code, reservation.getReservationCode());
            AuditLogContext.set("voucherOverRedeemed", code);
        }
    }

    // ------------------------------------------------------------------ release & cancellation

    @Override
    @Transactional
    public void cancelByCustomer(String reservationCode, Long userId) {
        cancellationService.cancelByCustomer(reservationCode, userId);
    }

    @Override
    @Transactional
    public void cancel(String reservationCode) {
        cancellationService.cancel(reservationCode);
    }

    @Override
    @Transactional
    public void expire(String reservationCode) {
        cancellationService.expire(reservationCode);
    }

    @Override
    @Transactional
    public void fail(String reservationCode) {
        cancellationService.fail(reservationCode);
    }

    @Override
    @Transactional
    public void failAndRequestRefund(String reservationCode) {
        cancellationService.failAndRequestRefund(reservationCode);
    }

    @Override
    @Transactional
    public void forceCancel(String reservationCode) {
        cancellationService.forceCancel(reservationCode);
    }

    @Override
    @Transactional
    public void markRefunded(String reservationCode) {
        cancellationService.markRefunded(reservationCode);
    }

    // ------------------------------------------------------------------ helpers

    private static List<Long> requireSeats(ReservationRedisDTO hold) {
        List<Long> seatIds = hold.getSeatsIds();
        if (seatIds == null || seatIds.isEmpty()) {
            throw BookingException.permanent(ErrorCode.NO_SEAT_SELECTED, HttpStatus.BAD_REQUEST);
        }
        return seatIds;
    }

    private static boolean isQuoted(Reservation reservation) {
        return reservation.getOriginalAmount() != null
                && reservation.getTotalAmount() != null
                && reservation.getOriginalAmount().signum() > 0;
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

    /** Seat prices come from hold snapshot (DB fallback); combos always come strictly from DB. */
    private Price price(ReservationRedisDTO hold, List<Long> seatIds, Long reservationId) {
        BigDecimal seatTotal = snapshotTotal(hold.getSeatPrices(), seatIds)
                .orElseGet(() -> cinemaApi.findSeatsByIds(seatIds).stream()
                        .map(seat -> Optional.ofNullable(seat.getPrice()).orElseThrow(() ->
                                BookingException.permanent(ErrorCode.RESERVATION_INVALID_DATA, HttpStatus.CONFLICT)))
                        .reduce(BigDecimal.ZERO, BigDecimal::add));
        BigDecimal comboTotal = reservationId != null
                ? Optional.ofNullable(comboRepository.sumSubtotalByReservationId(reservationId)).orElse(BigDecimal.ZERO)
                : BigDecimal.ZERO;
        BigDecimal original = seatTotal.add(comboTotal);
        String voucher = hold.getVoucherCode();
        if (voucher == null || voucher.isBlank()) {
            return new Price(original, BigDecimal.ZERO, original, comboTotal);
        }
        VoucherCalculation calc = catalogApi.calculateVoucher(voucher, original, hold.getUserId());
        return new Price(original, calc.getDiscountAmount(), calc.getFinalAmount(), comboTotal);
    }

    private static Optional<BigDecimal> snapshotTotal(Map<Long, BigDecimal> prices, List<Long> seatIds) {
        if (prices == null || prices.isEmpty()) {
            return Optional.empty();
        }
        BigDecimal total = BigDecimal.ZERO;
        for (Long seatId : seatIds) {
            BigDecimal price = prices.get(seatId);
            if (price == null) {
                return Optional.empty();
            }
            total = total.add(price);
        }
        return Optional.of(total);
    }

    private record Price(BigDecimal original, BigDecimal discount, BigDecimal total, BigDecimal comboAmount) {
        void applyTo(Reservation reservation, String voucherCode) {
            reservation.setOriginalAmount(original);
            reservation.setDiscountAmount(discount);
            reservation.setComboAmount(comboAmount);
            reservation.setTotalAmount(total);
            reservation.setVoucherCode(voucherCode);
        }
    }
}
