package com.dawn.booking.combo.service.impl;

import com.dawn.booking.combo.dto.request.AdminComboRequest;
import com.dawn.booking.combo.dto.request.ReservationCombosRequest;
import com.dawn.booking.combo.dto.response.AdminComboResponse;
import com.dawn.booking.combo.dto.response.ComboResponse;
import com.dawn.booking.combo.dto.response.ReservationComboSummary;
import com.dawn.booking.exception.BookingException;
import com.dawn.booking.combo.model.Combo;
import com.dawn.booking.model.Reservation;
import com.dawn.booking.combo.model.ReservationCombo;
import com.dawn.booking.combo.repository.ComboRepository;
import com.dawn.booking.combo.repository.ReservationComboRepository;
import com.dawn.booking.repository.ReservationRepository;
import com.dawn.booking.combo.service.ComboService;
import com.dawn.booking.service.ReservationQueryService;
import com.dawn.common.core.annotation.AuditLog;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.LogConstant;
import com.dawn.common.core.constant.ReservationStatus;
import com.dawn.common.core.exception.wrapper.ResourceAlreadyExistedException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.core.utils.AfterCommit;
import com.dawn.common.infra.redis.service.TwoTierCache;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ComboServiceImpl implements ComboService {

    private static final String ACTIVE_COMBOS_CACHE_KEY = "catalog:combos:active";
    private static final Duration ACTIVE_COMBOS_TTL = Duration.ofMinutes(10);

    private final ComboRepository comboRepository;
    private final ReservationComboRepository reservationComboRepository;
    private final ReservationRepository reservationRepository;
    private final ReservationQueryService queryService;
    private final TwoTierCache twoTierCache;

    @Override
    @Transactional(readOnly = true)
    public List<ComboResponse> listActive() {
        return twoTierCache.getOrLoad(
                        ACTIVE_COMBOS_CACHE_KEY,
                        ComboResponse[].class,
                        ACTIVE_COMBOS_TTL,
                        () -> comboRepository.findByIsActiveTrueOrderBySortOrderAscIdAsc().stream()
                                .map(c -> new ComboResponse(c.getId(), c.getCode(), c.getName(), c.getDescription(), c.getPrice(), c.getSortOrder()))
                                .toArray(ComboResponse[]::new))
                .map(Arrays::asList)
                .orElseGet(List::of);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdminComboResponse> listAllAdmin() {
        return comboRepository.findAllByOrderBySortOrderAscIdAsc().stream()
                .map(ComboServiceImpl::toAdminResponse)
                .toList();
    }

    @Override
    @Transactional
    @AuditLog(action = LogConstant.Action.COMBO_CREATE, entity = LogConstant.Entity.COMBO,
            entityClass = Combo.class, toState = "#request.isActive() == false ? 'INACTIVE' : 'ACTIVE'",
            metadata = "'CREATE code=' + #request.code() + ', price=' + #request.price()")
    public AdminComboResponse create(AdminComboRequest request) {
        String code = normalizeCode(request.code());
        if (comboRepository.existsByCodeIgnoreCase(code)) {
            throw new ResourceAlreadyExistedException(ErrorCode.COMBO_CODE_EXISTED.format());
        }
        Combo saved = comboRepository.save(Combo.builder()
                .code(code)
                .name(request.name().trim())
                .description(blankToNull(request.description()))
                .price(request.price())
                .sortOrder(request.sortOrder() != null ? request.sortOrder() : 0)
                .isActive(request.isActive() == null || request.isActive())
                .build());
        evictActiveCacheAfterCommit();
        return toAdminResponse(saved);
    }

    @Override
    @Transactional
    @AuditLog(action = LogConstant.Action.COMBO_UPDATE, entity = LogConstant.Entity.COMBO,
            entityId = "#id", entityClass = Combo.class,
            metadata = "'UPDATE code=' + #request.code() + ', price=' + #request.price()")
    public AdminComboResponse update(Long id, AdminComboRequest request) {
        Combo combo = comboRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.COMBO_NOT_FOUND.format()));
        String code = normalizeCode(request.code());
        if (comboRepository.existsByCodeIgnoreCaseAndIdNot(code, id)) {
            throw new ResourceAlreadyExistedException(ErrorCode.COMBO_CODE_EXISTED.format());
        }
        combo.setCode(code);
        combo.setName(request.name().trim());
        combo.setDescription(blankToNull(request.description()));
        combo.setPrice(request.price());
        if (request.sortOrder() != null) {
            combo.setSortOrder(request.sortOrder());
        }
        if (request.isActive() != null) {
            combo.setIsActive(request.isActive());
        }
        AdminComboResponse response = toAdminResponse(comboRepository.save(combo));
        evictActiveCacheAfterCommit();
        return response;
    }

    @Override
    @Transactional
    @AuditLog(action = LogConstant.Action.COMBO_STATUS_UPDATE, entity = LogConstant.Entity.COMBO,
            entityId = "#id", entityClass = Combo.class,
            fromState = "#active ? 'INACTIVE' : 'ACTIVE'", toState = "#active ? 'ACTIVE' : 'INACTIVE'",
            metadata = "'STATUS active=' + #active")
    public AdminComboResponse updateStatus(Long id, boolean active) {
        Combo combo = comboRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.COMBO_NOT_FOUND.format()));
        combo.setIsActive(active);
        AdminComboResponse response = toAdminResponse(comboRepository.save(combo));
        evictActiveCacheAfterCommit();
        return response;
    }

    private void evictActiveCacheAfterCommit() {
        AfterCommit.run("evict-active-combos", () -> twoTierCache.evict(ACTIVE_COMBOS_CACHE_KEY));
    }

    private static AdminComboResponse toAdminResponse(Combo c) {
        return new AdminComboResponse(
                c.getId(), c.getCode(), c.getName(), c.getDescription(),
                c.getPrice(), c.getSortOrder(), c.getIsActive(),
                c.getCreatedAt(), c.getUpdatedAt()
        );
    }

    private static String normalizeCode(String raw) {
        return raw.trim().toUpperCase();
    }

    private static String blankToNull(String raw) {
        return raw == null || raw.isBlank() ? null : raw.trim();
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
