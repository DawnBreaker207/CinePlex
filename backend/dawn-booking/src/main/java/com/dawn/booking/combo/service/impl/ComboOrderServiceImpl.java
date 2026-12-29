package com.dawn.booking.combo.service.impl;

import com.dawn.booking.combo.dto.request.CounterComboOrderRequest;
import com.dawn.booking.combo.dto.response.ComboOrderResponse;
import com.dawn.booking.combo.model.Combo;
import com.dawn.booking.combo.model.ComboOrder;
import com.dawn.booking.combo.model.ComboOrderItem;
import com.dawn.booking.model.Reservation;
import com.dawn.booking.combo.repository.ComboOrderItemRepository;
import com.dawn.booking.combo.repository.ComboOrderRepository;
import com.dawn.booking.combo.repository.ComboRepository;
import com.dawn.booking.repository.ReservationRepository;
import com.dawn.booking.combo.service.ComboOrderService;
import com.dawn.common.core.annotation.AuditLog;
import com.dawn.common.core.annotation.DistributedIdempotent;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.LogConstant;
import com.dawn.common.core.exception.ApiException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.core.model.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ComboOrderServiceImpl implements ComboOrderService {

    private static final String ORDER_CODE_PREFIX = "CB-";
    private static final Set<String> ALLOWED_PAY_METHODS = Set.of("CASH", "CARD", "TRANSFER", "VIETQR");

    private final ComboRepository comboRepository;
    private final ComboOrderRepository orderRepository;
    private final ComboOrderItemRepository itemRepository;
    private final ReservationRepository reservationRepository;
    private final Clock clock;

    @Override
    @Transactional
    @DistributedIdempotent(prefix = "idemp:counter-combo:", key = "#staff.id + ':' + #request.payMethod() + ':' + (#request.reservationCode() == null ? '' : #request.reservationCode()) + ':' + #request.items().toString()", ttlSeconds = 10, failClosed = true)
    @AuditLog(action = LogConstant.Action.COMBO_COUNTER_SALE, entity = LogConstant.Entity.COMBO_ORDER,
            entityClass = ComboOrder.class, toState = "'COLLECTED'",
            metadata = "'COUNTER_COMBO payMethod=' + #request.payMethod()")
    public ComboOrderResponse counterSell(CounterComboOrderRequest request, AuthenticatedUser staff) {
        String payMethod = request.payMethod().trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_PAY_METHODS.contains(payMethod)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.PROVIDER_NOT_SUPPORTED.format());
        }

        Long reservationId = null;
        String reservationCode = blankToNull(request.reservationCode());
        if (reservationCode != null) {
            reservationCode = reservationCode.toUpperCase(Locale.ROOT);
            Reservation reservation = reservationRepository.findByReservationCode(reservationCode)
                    .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.RESERVATION_NOT_FOUND.format()));
            reservationId = reservation.getId();
        }

        Map<Long, Integer> merged = new LinkedHashMap<>();
        for (CounterComboOrderRequest.Item item : request.items()) {
            merged.merge(item.comboId(), item.quantity(), (a, b) -> Math.min(20, a + b));
        }
        List<Long> ids = new ArrayList<>(merged.keySet());
        Map<Long, Combo> catalog = comboRepository.findByIdInAndIsActiveTrue(ids).stream()
                .collect(Collectors.toMap(Combo::getId, Function.identity()));
        if (catalog.size() != ids.size()) {
            throw new ResourceNotFoundException(ErrorCode.COMBO_NOT_FOUND.format());
        }

        BigDecimal total = BigDecimal.ZERO;
        List<ComboOrderItem> items = new ArrayList<>(ids.size());
        for (Map.Entry<Long, Integer> entry : merged.entrySet()) {
            Combo combo = catalog.get(entry.getKey());
            int qty = entry.getValue();
            BigDecimal subtotal = combo.getPrice().multiply(BigDecimal.valueOf(qty));
            total = total.add(subtotal);
            items.add(ComboOrderItem.builder()
                    .comboId(combo.getId())
                    .quantity(qty)
                    .unitPrice(combo.getPrice())
                    .subtotal(subtotal)
                    .build());
        }

        Instant now = clock.instant();
        // Walk-in counter combo sales are handed over immediately.
        ComboOrder order = orderRepository.saveAndFlush(ComboOrder.builder()
                .orderCode(ORDER_CODE_PREFIX + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT))
                .reservationId(reservationId)
                .userId(staff.getId())
                .soldChannel(ComboOrder.SoldChannel.COUNTER)
                .status(ComboOrder.Status.COLLECTED)
                .payMethod(payMethod)
                .customerName(blankToNull(request.customerName()))
                .totalAmount(total)
                .collectedAt(now)
                .collectedBy(staff.getId())
                .build());

        for (ComboOrderItem item : items) {
            item.setComboOrderId(order.getId());
        }
        itemRepository.saveAll(items);

        return toResponse(order, items, catalog, reservationCode);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ComboOrderResponse> listPendingPickups(String query) {
        String normalized = blankToNull(query);
        String q = normalized != null ? normalized.toLowerCase(Locale.ROOT) : null;

        List<ComboOrder> orders = orderRepository.findByStatusOrderByCreatedAtAsc(ComboOrder.Status.CONFIRMED);
        if (orders.isEmpty()) {
            return List.of();
        }

        List<Long> resIds = orders.stream()
                .map(ComboOrder::getReservationId)
                .filter(id -> id != null)
                .distinct()
                .toList();
        Map<Long, String> resCodes = resIds.isEmpty()
                ? Map.of()
                : reservationRepository.findAllById(resIds).stream()
                        .collect(Collectors.toMap(Reservation::getId, Reservation::getReservationCode));

        List<ComboOrder> filtered = q == null ? orders : orders.stream()
                .filter(o -> containsIgnoreCase(o.getOrderCode(), q)
                        || containsIgnoreCase(o.getCustomerName(), q)
                        || (o.getReservationId() != null && containsIgnoreCase(resCodes.get(o.getReservationId()), q)))
                .toList();
        if (filtered.isEmpty()) {
            return List.of();
        }

        List<Long> orderIds = filtered.stream().map(ComboOrder::getId).toList();
        Map<Long, List<ComboOrderItem>> itemsByOrder = itemRepository.findByComboOrderIdInOrderByIdAsc(orderIds)
                .stream()
                .collect(Collectors.groupingBy(ComboOrderItem::getComboOrderId));
        Set<Long> comboIds = itemsByOrder.values().stream()
                .flatMap(List::stream)
                .map(ComboOrderItem::getComboId)
                .collect(Collectors.toSet());
        Map<Long, Combo> combos = comboIds.isEmpty()
                ? Map.of()
                : comboRepository.findAllById(comboIds).stream()
                        .collect(Collectors.toMap(Combo::getId, Function.identity()));

        return filtered.stream()
                .map(o -> toResponse(
                        o,
                        itemsByOrder.getOrDefault(o.getId(), List.of()),
                        combos,
                        o.getReservationId() != null ? resCodes.get(o.getReservationId()) : null))
                .toList();
    }

    @Override
    @Transactional
    @AuditLog(action = LogConstant.Action.COMBO_COLLECT, entity = LogConstant.Entity.COMBO_ORDER,
            entityId = "#orderCode", entityClass = ComboOrder.class,
            fromState = "'CONFIRMED'", toState = "'COLLECTED'",
            metadata = "'COLLECT_COMBO'")
    public ComboOrderResponse collect(String orderCode, AuthenticatedUser staff) {
        String code = orderCode.trim().toUpperCase(Locale.ROOT);
        Instant now = clock.instant();
        int updated = orderRepository.markCollectedIfStatus(
                code, ComboOrder.Status.CONFIRMED, ComboOrder.Status.COLLECTED, now, staff.getId());
        if (updated == 0) {
            ComboOrder existing = orderRepository.findByOrderCode(code)
                    .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.COMBO_ORDER_NOT_FOUND.format()));
            if (existing.getStatus() == ComboOrder.Status.COLLECTED) {
                throw new ApiException(HttpStatus.CONFLICT, ErrorCode.COMBO_ORDER_ALREADY_COLLECTED.format());
            }
            throw new ApiException(HttpStatus.CONFLICT, ErrorCode.INVALID_STATE_TRANSITION.format(existing.getStatus(), ComboOrder.Status.COLLECTED));
        }
        ComboOrder saved = orderRepository.findByOrderCode(code)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.COMBO_ORDER_NOT_FOUND.format()));

        List<ComboOrderItem> items = itemRepository.findByComboOrderIdOrderByIdAsc(saved.getId());
        Map<Long, Combo> combos = items.isEmpty()
                ? Map.of()
                : comboRepository.findAllById(items.stream().map(ComboOrderItem::getComboId).toList()).stream()
                        .collect(Collectors.toMap(Combo::getId, Function.identity()));
        String resCode = saved.getReservationId() != null
                ? reservationRepository.findById(saved.getReservationId()).map(Reservation::getReservationCode).orElse(null)
                : null;
        return toResponse(saved, items, combos, resCode);
    }

    private static ComboOrderResponse toResponse(
            ComboOrder order,
            List<ComboOrderItem> items,
            Map<Long, Combo> combos,
            String reservationCode) {
        List<ComboOrderResponse.Item> itemDtos = items.stream().map(i -> {
            Combo c = combos.get(i.getComboId());
            return new ComboOrderResponse.Item(
                    i.getComboId(),
                    c != null ? c.getCode() : String.valueOf(i.getComboId()),
                    c != null ? c.getName() : "Combo",
                    i.getQuantity(),
                    i.getUnitPrice(),
                    i.getSubtotal()
            );
        }).toList();
        return new ComboOrderResponse(
                order.getOrderCode(),
                reservationCode,
                order.getSoldChannel().name(),
                order.getStatus().name(),
                order.getPayMethod(),
                order.getCustomerName(),
                order.getTotalAmount(),
                order.getCollectedAt(),
                order.getCreatedAt(),
                itemDtos
        );
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static boolean containsIgnoreCase(String value, String lowerQuery) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowerQuery);
    }
}
