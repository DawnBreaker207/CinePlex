package com.dawn.booking.service.impl;

import com.dawn.booking.dto.response.BoxOfficeDayResponse;
import com.dawn.booking.dto.response.ReservationResponse;
import com.dawn.booking.helper.ReservationViewAssembler;
import com.dawn.booking.combo.model.ComboOrder;
import com.dawn.booking.model.Reservation;
import com.dawn.booking.model.ReservationChannel;
import com.dawn.booking.model.Ticket;
import com.dawn.booking.combo.repository.ComboOrderRepository;
import com.dawn.booking.repository.ReservationRepository;
import com.dawn.booking.repository.TicketRepository;
import com.dawn.booking.service.CounterOpsService;
import com.dawn.common.core.annotation.AuditLog;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.LogConstant;
import com.dawn.common.core.constant.ReservationStatus;
import com.dawn.common.core.exception.ApiException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.core.model.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class CounterOpsServiceImpl implements CounterOpsService {

    private static final ZoneId CINEMA_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final ReservationRepository reservationRepository;
    private final TicketRepository ticketRepository;
    private final ComboOrderRepository comboOrderRepository;
    private final ReservationViewAssembler assembler;
    private final Clock clock;

    @Override
    @Transactional
    @AuditLog(action = LogConstant.Action.TICKET_COLLECT, entity = LogConstant.Entity.RESERVATION,
            entityId = "#reservationCode", entityClass = Reservation.class,
            fromState = "'UNCOLLECTED'", toState = "'COLLECTED'",
            metadata = "'COLLECT_TICKET'")
    public ReservationResponse collectTickets(String reservationCode, AuthenticatedUser staff) {
        String code = reservationCode.trim().toUpperCase(Locale.ROOT);
        Instant now = clock.instant();
        int updated = reservationRepository.markTicketsCollected(
                code, ReservationStatus.CONFIRMED, now, staff.getId());
        if (updated == 0) {
            Reservation existing = reservationRepository.findByReservationCode(code)
                    .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.RESERVATION_NOT_FOUND.format()));
            if (existing.getReservationStatus() != ReservationStatus.CONFIRMED) {
                throw new ApiException(HttpStatus.CONFLICT, ErrorCode.RESERVATION_INVALID_STATUS.format());
            }
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.RESERVATION_ALREADY_COLLECTED.format());
        }
        Reservation saved = reservationRepository.findByReservationCode(code)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.RESERVATION_NOT_FOUND.format()));
        return assembler.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public ReservationResponse lookupByCode(String code) {
        if (code == null || code.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.RESERVATION_NOT_FOUND.format());
        }
        String normalized = code.trim().toUpperCase(Locale.ROOT);

        // Support lookup by single ticket ID ("TK-12" or "12") in addition to reservationCode.
        Long ticketId = parseTicketId(normalized);
        if (ticketId != null) {
            Ticket ticket = ticketRepository.findById(ticketId)
                    .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.RESERVATION_NOT_FOUND.format()));
            Reservation reservation = reservationRepository.findById(ticket.getReservationId())
                    .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.RESERVATION_NOT_FOUND.format()));
            return assembler.toResponse(reservation);
        }

        Reservation reservation = reservationRepository.findByReservationCode(normalized)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.RESERVATION_NOT_FOUND.format()));
        return assembler.toResponse(reservation);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReservationResponse> searchByPhone(String phone) {
        String cleaned = phone == null ? "" : phone.replaceAll("[\\s\\-()]", "");
        if (cleaned.length() < 6 || cleaned.length() > 15) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.RESERVATION_INVALID_DATA.format());
        }
        Instant cutoff = clock.instant().minus(Duration.ofDays(30));
        return reservationRepository
                .findTop20ByCustomerPhoneAndCreatedAtAfterAndIsDeletedFalseOrderByCreatedAtDesc(cleaned, cutoff)
                .stream()
                .map(assembler::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public BoxOfficeDayResponse getBoxOfficeDay(LocalDate date) {
        LocalDate target = date != null ? date : LocalDate.now(clock.withZone(CINEMA_ZONE));
        Instant start = target.atStartOfDay(CINEMA_ZONE).toInstant();
        Instant end = target.plusDays(1).atStartOfDay(CINEMA_ZONE).toInstant();

        List<Reservation> dayReservations = reservationRepository
                .findByCreatedAtBetweenAndIsDeletedFalseOrderByCreatedAtDesc(start, end);
        List<Reservation> counterTickets = dayReservations.stream()
                .filter(r -> r.getChannel() == ReservationChannel.COUNTER
                        && r.getReservationStatus() == ReservationStatus.CONFIRMED)
                .toList();
        BigDecimal counterTicketRevenue = counterTickets.stream()
                .map(Reservation::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        int onlineCollected = (int) reservationRepository
                .findByCollectedAtBetweenAndIsDeletedFalse(start, end).stream()
                .filter(r -> r.getChannel() == ReservationChannel.ONLINE)
                .count();

        List<ComboOrder> dayCombos = comboOrderRepository
                .findByCreatedAtBetweenOrderByCreatedAtDesc(start, end).stream()
                .filter(o -> o.getSoldChannel() == ComboOrder.SoldChannel.COUNTER)
                .toList();
        BigDecimal counterComboRevenue = dayCombos.stream()
                .map(ComboOrder::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<BoxOfficeDayResponse.Entry> entries = new ArrayList<>();
        for (Reservation r : counterTickets) {
            entries.add(new BoxOfficeDayResponse.Entry(
                    "TICKET",
                    r.getReservationCode(),
                    r.getCustomerName(),
                    r.getReservationStatus().name(),
                    r.getTotalAmount(),
                    r.getCreatedAt()
            ));
        }
        for (ComboOrder o : dayCombos) {
            entries.add(new BoxOfficeDayResponse.Entry(
                    "COMBO",
                    o.getOrderCode(),
                    o.getCustomerName(),
                    o.getStatus().name(),
                    o.getTotalAmount(),
                    o.getCreatedAt()
            ));
        }
        entries.sort(Comparator.comparing(BoxOfficeDayResponse.Entry::timestamp,
                Comparator.nullsLast(Comparator.reverseOrder())));
        if (entries.size() > 20) {
            entries = entries.subList(0, 20);
        }

        return new BoxOfficeDayResponse(
                target,
                counterTickets.size(),
                counterTicketRevenue,
                onlineCollected,
                dayCombos.size(),
                counterComboRevenue,
                counterTicketRevenue.add(counterComboRevenue),
                entries
        );
    }

    @Override
    @Transactional(readOnly = true)
    public ShowtimeCancelImpact getShowtimeCancelImpact(Long showtimeId) {
        List<Reservation> affected = reservationRepository.findByShowtimeIdAndReservationStatusIn(
                showtimeId, List.of(ReservationStatus.CONFIRMED, ReservationStatus.PENDING));
        int confirmed = 0;
        int pending = 0;
        BigDecimal totalPaid = BigDecimal.ZERO;
        for (Reservation r : affected) {
            if (r.getReservationStatus() == ReservationStatus.CONFIRMED) {
                confirmed++;
                if (r.getTotalAmount() != null) {
                    totalPaid = totalPaid.add(r.getTotalAmount());
                }
            } else {
                pending++;
            }
        }
        return new ShowtimeCancelImpact(showtimeId, confirmed, pending, totalPaid);
    }

    private static Long parseTicketId(String normalized) {
        String candidate = normalized.startsWith("TK-") ? normalized.substring(3) : normalized;
        if (candidate.isEmpty() || !candidate.chars().allMatch(Character::isDigit)) {
            return null;
        }
        try {
            return Long.parseLong(candidate);
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
