package com.dawn.booking.service.impl;

import com.dawn.booking.dto.request.ReservationCombosRequest;
import com.dawn.booking.dto.response.ComboResponse;
import com.dawn.booking.dto.response.ReservationComboSummary;
import com.dawn.booking.exception.BookingException;
import com.dawn.booking.model.Combo;
import com.dawn.booking.model.Reservation;
import com.dawn.booking.model.ReservationCombo;
import com.dawn.booking.repository.ComboRepository;
import com.dawn.booking.repository.ReservationComboRepository;
import com.dawn.booking.repository.ReservationRepository;
import com.dawn.booking.service.ComboService;
import com.dawn.booking.service.ReservationQueryService;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.ReservationStatus;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ComboServiceImpl implements ComboService {

    private final ComboRepository comboRepository;
    private final ReservationComboRepository reservationComboRepository;
    private final ReservationRepository reservationRepository;
    private final ReservationQueryService queryService;

    @Override
    @Transactional(readOnly = true)
    public List<ComboResponse> listActive() {
        return comboRepository.findByIsActiveTrueOrderBySortOrderAscIdAsc().stream()
                .map(c -> new ComboResponse(c.getId(), c.getCode(), c.getName(), c.getDescription(), c.getPrice(), c.getSortOrder()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ReservationComboSummary getForReservation(String reservationCode) {
        Reservation reservation = reservationRepository.findByReservationCode(reservationCode)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.RESERVATION_NOT_FOUND.format()));
        return buildSummary(reservation);
    }

    @Override
    @Transactional
    public ReservationComboSummary replaceForReservation(String reservationCode, Long userId, ReservationCombosRequest request) {
        queryService.assertOwnedBy(reservationCode, userId);
        Reservation reservation = reservationRepository.findByReservationCode(reservationCode)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.RESERVATION_NOT_FOUND.format()));
        if (reservation.getReservationStatus() != ReservationStatus.PENDING) {
            throw BookingException.permanent(ErrorCode.RESERVATION_INVALID_STATUS, HttpStatus.CONFLICT);
        }

        // Deduplicate comboIds defensively before persisting.
        Map<Long, Integer> merged = new LinkedHashMap<>();
        for (ReservationCombosRequest.Item item : request.items()) {
            merged.merge(item.comboId(), item.quantity(), (a, b) -> Math.min(20, a + b));
        }

        reservationComboRepository.deleteByReservationId(reservation.getId());
        BigDecimal comboTotal = BigDecimal.ZERO;

        if (!merged.isEmpty()) {
            List<Long> ids = new ArrayList<>(merged.keySet());
            Map<Long, Combo> catalog = comboRepository.findByIdInAndIsActiveTrue(ids).stream()
                    .collect(Collectors.toMap(Combo::getId, Function.identity()));
            if (catalog.size() != ids.size()) {
                throw new ResourceNotFoundException("One or more combos are unavailable.");
            }
            List<ReservationCombo> rows = new ArrayList<>(ids.size());
            for (Map.Entry<Long, Integer> entry : merged.entrySet()) {
                Combo combo = catalog.get(entry.getKey());
                int qty = entry.getValue();
                BigDecimal unitPrice = combo.getPrice();
                BigDecimal subtotal = unitPrice.multiply(BigDecimal.valueOf(qty));
                comboTotal = comboTotal.add(subtotal);
                rows.add(ReservationCombo.builder()
                        .reservationId(reservation.getId())
                        .comboId(combo.getId())
                        .quantity(qty)
                        .unitPrice(unitPrice)
                        .subtotal(subtotal)
                        .build());
            }
            reservationComboRepository.saveAll(rows);
        }

        reservation.setComboAmount(comboTotal);
        reservationRepository.save(reservation);
        return buildSummary(reservation);
    }

    private ReservationComboSummary buildSummary(Reservation reservation) {
        List<ReservationCombo> rows = reservationComboRepository.findByReservationIdOrderByIdAsc(reservation.getId());
        if (rows.isEmpty()) {
            return new ReservationComboSummary(reservation.getReservationCode(), BigDecimal.ZERO, List.of());
        }
        Map<Long, Combo> combos = comboRepository.findAllById(
                rows.stream().map(ReservationCombo::getComboId).toList()
        ).stream().collect(Collectors.toMap(Combo::getId, Function.identity()));

        BigDecimal total = BigDecimal.ZERO;
        List<ReservationComboSummary.Item> items = new ArrayList<>(rows.size());
        for (ReservationCombo row : rows) {
            Combo combo = combos.get(row.getComboId());
            total = total.add(row.getSubtotal());
            items.add(new ReservationComboSummary.Item(
                    row.getComboId(),
                    combo != null ? combo.getCode() : String.valueOf(row.getComboId()),
                    combo != null ? combo.getName() : "Combo",
                    row.getQuantity(),
                    row.getUnitPrice(),
                    row.getSubtotal()
            ));
        }
        return new ReservationComboSummary(reservation.getReservationCode(), total, items);
    }
}
