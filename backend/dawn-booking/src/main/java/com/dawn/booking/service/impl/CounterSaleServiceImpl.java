package com.dawn.booking.service.impl;

import com.dawn.booking.combo.dto.request.CounterComboOrderRequest;
import com.dawn.booking.combo.dto.response.ComboOrderResponse;
import com.dawn.booking.combo.service.ComboOrderService;
import com.dawn.booking.dto.request.CounterSaleRequest;
import com.dawn.booking.dto.response.ReservationResponse;
import com.dawn.booking.exception.BookingException;
import com.dawn.booking.helper.ReservationNotificationHelper;
import com.dawn.booking.helper.ReservationViewAssembler;
import com.dawn.booking.model.Reservation;
import com.dawn.booking.model.ReservationChannel;
import com.dawn.booking.repository.ReservationRepository;
import com.dawn.booking.service.CounterSaleService;
import com.dawn.booking.service.ReservationRedisService;
import com.dawn.booking.service.TicketService;
import com.dawn.catalog.api.CatalogModuleApi;
import com.dawn.catalog.dto.response.VoucherCalculation;
import com.dawn.cinema.api.CinemaModuleApi;
import com.dawn.cinema.dto.response.SeatResponse;
import com.dawn.cinema.dto.response.ShowtimeResponse;
import com.dawn.common.core.annotation.AuditLog;
import com.dawn.common.core.annotation.DistributedIdempotent;
import com.dawn.common.core.aspect.AuditLogContext;
import com.dawn.common.core.constant.Constants;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.LogConstant;
import com.dawn.common.core.constant.ReservationStatus;
import com.dawn.common.core.constant.ShowtimeStatus;
import com.dawn.common.core.model.AuthenticatedUser;
import com.dawn.common.core.service.CounterSalePaymentRecorder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class CounterSaleServiceImpl implements CounterSaleService {

    private static final String COUNTER_CODE_PREFIX = "CT-";

    private final ReservationRepository reservationRepository;
    private final CinemaModuleApi cinemaApi;
    private final CatalogModuleApi catalogApi;
    private final ComboOrderService comboOrderService;
    private final CounterSalePaymentRecorder paymentRecorder;
    private final ReservationRedisService reservationRedisService;
    private final TicketService ticketService;
    private final ReservationViewAssembler assembler;
    private final ReservationNotificationHelper notifications;
    private final Clock clock;

    @Override
    @Transactional
    @DistributedIdempotent(prefix = "idemp:counter:", key = "#request.showtimeId + ':' + #request.seatIds.toString()", ttlSeconds = 15, failClosed = true)
    @AuditLog(action = LogConstant.Action.COUNTER_SALE, entity = LogConstant.Entity.RESERVATION,
            metadata = "'BOX_OFFICE showtimeId=' + #audit['showtimeId'] + ', seats=' + #audit['seats'] + ', total=' + #audit['total']")
    public ReservationResponse sell(CounterSaleRequest request, AuthenticatedUser staff) {
        ShowtimeResponse showtime = cinemaApi.findShowtimeById(request.getShowtimeId());
        if (ShowtimeStatus.CANCELED.name().equals(showtime.getStatus())) {
            throw BookingException.permanent(ErrorCode.SHOWTIME_CANCELED, HttpStatus.BAD_REQUEST);
        }
        LocalDateTime counterCutoff = LocalDateTime.of(showtime.getShowDate(), showtime.getShowTime())
                .plusMinutes(Constants.COUNTER_SALE_GRACE_MINUTES);
        if (LocalDateTime.now(clock).isAfter(counterCutoff)) {
            throw BookingException.permanent(ErrorCode.RESERVATION_PAST_SHOWTIME, HttpStatus.BAD_REQUEST);
        }

        List<Long> seatIds = request.getSeatIds();
        for (Long seatId : seatIds) {
            if (reservationRedisService.getSeatOwner(seatId) != null) {
                throw BookingException.permanent(ErrorCode.SEAT_UNAVAILABLE, HttpStatus.CONFLICT);
            }
        }
        List<SeatResponse> seats = cinemaApi.findSeatsByIds(seatIds);
        if (seats.size() != seatIds.size()
                || seats.stream().anyMatch(s -> !Objects.equals(s.getShowtimeId(), showtime.getId()))) {
            throw BookingException.permanent(ErrorCode.RESERVATION_SEATS_NOT_FOUND_DB, HttpStatus.BAD_REQUEST);
        }
        // A seat without a price is a data error, not a free ticket.
        if (seats.stream().anyMatch(s -> s.getPrice() == null)) {
            throw BookingException.permanent(ErrorCode.RESERVATION_INVALID_DATA, HttpStatus.CONFLICT);
        }
        BigDecimal originalTotal = seats.stream().map(SeatResponse::getPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
        String voucherCode = blankToNull(request.getVoucherCode());
        BigDecimal discountAmount = BigDecimal.ZERO;
        BigDecimal total = originalTotal;
        if (voucherCode != null) {
            VoucherCalculation calc = catalogApi.redeemVoucherForCounter(voucherCode, originalTotal);
            voucherCode = calc.getCode();
            discountAmount = calc.getDiscountAmount();
            total = calc.getFinalAmount();
        }

        Reservation reservation = reservationRepository.saveAndFlush(Reservation.builder()
                .reservationCode(COUNTER_CODE_PREFIX + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .userId(staff.getId())
                .showtimeId(showtime.getId())
                .channel(ReservationChannel.COUNTER)
                .customerName(blankToNull(request.getCustomerName()))
                .customerPhone(blankToNull(request.getCustomerPhone()))
                .reservationStatus(ReservationStatus.CONFIRMED)
                .voucherCode(voucherCode)
                .originalAmount(originalTotal)
                .discountAmount(discountAmount)
                .totalAmount(total)
                .isPaid(true)
                .isDeleted(false)
                .build());

        int booked = cinemaApi.bookSeats(showtime.getId(), seatIds, reservation.getId());
        if (booked != seatIds.size()) {
            throw BookingException.permanent(ErrorCode.SEAT_UNAVAILABLE, HttpStatus.CONFLICT);
        }
        ticketService.createTickets(reservation, seats);
        paymentRecorder.recordCounterSalePayment(
                reservation.getId(), reservation.getReservationCode(), total, request.getPaymentMethod(), seatIds);

        ComboOrderResponse comboOrder = null;
        if (request.getComboItems() != null && !request.getComboItems().isEmpty()) {
            String comboPayMethod = normalizeComboPayMethod(request.getPaymentMethod());
            comboOrder = comboOrderService.counterSell(
                    new CounterComboOrderRequest(
                            request.getComboItems(),
                            comboPayMethod,
                            blankToNull(request.getCustomerName()),
                            reservation.getReservationCode()),
                    staff);
        }

        // Online buyers watching this showtime see the seats disappear.
        notifications.seatsChangedAfterCommit(
                showtime.getId(), staff.getId(), seatIds, Constants.SSE_SEAT_BOOKED);
        notifications.dashboardRefreshAfterCommit(reservation.getReservationCode());

        AuditLogContext.set("showtimeId", showtime.getId());
        AuditLogContext.set("seats", seatIds);
        AuditLogContext.set("total", total);
        log.info("Staff {} sold {} seats for showtime {} as {}", staff.getUsername(), seatIds.size(),
                showtime.getId(), reservation.getReservationCode());
        ReservationResponse response = assembler.toResponse(reservation, showtime, seats);
        response.setOriginalAmount(originalTotal);
        response.setDiscountAmount(discountAmount);
        response.setVoucherCode(voucherCode);
        if (comboOrder != null) {
            response.setComboOrder(comboOrder);
            response.setComboAmount(comboOrder.totalAmount());
        }
        return response;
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

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
