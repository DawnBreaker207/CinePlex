package com.dawn.booking.service;

import com.dawn.booking.combo.model.ComboOrder;
import com.dawn.booking.combo.repository.ComboOrderRepository;
import com.dawn.booking.model.ShiftReconciliation;
import com.dawn.booking.repository.ShiftReconciliationRepository;
import com.dawn.common.core.annotation.AuditLog;
import com.dawn.common.core.constant.LogConstant;
import com.dawn.common.core.model.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class CashflowLedgerService {

    private static final ZoneId CINEMA_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final JdbcClient jdbcClient;
    private final ComboOrderRepository comboOrderRepository;
    private final ShiftReconciliationRepository reconciliationRepository;
    private final Clock clock;

    public record CashflowSummary(
            LocalDate date,
            BigDecimal cashTicketAmount,
            BigDecimal cashComboAmount,
            BigDecimal expectedCash,
            BigDecimal cardAmount,
            BigDecimal transferAmount,
            BigDecimal onlineGatewayAmount,
            BigDecimal refundAmount,
            BigDecimal netTotal,
            Map<String, BigDecimal> byMethod,
            List<ShiftCloseDto> recentCloses
    ) {}

    public record ShiftCloseRequest(
            LocalDate shiftDate,
            String shiftLabel,
            BigDecimal countedCash,
            String notes
    ) {}

    public record ShiftCloseDto(
            Long id,
            LocalDate shiftDate,
            String shiftLabel,
            BigDecimal expectedCash,
            BigDecimal countedCash,
            BigDecimal cashVariance,
            BigDecimal cardAmount,
            BigDecimal transferAmount,
            BigDecimal ticketAmount,
            BigDecimal comboAmount,
            BigDecimal refundAmount,
            String notes,
            Long closedBy,
            Instant closedAt
    ) {}

    @Transactional(readOnly = true)
    public CashflowSummary getSummary(LocalDate date) {
        LocalDate target = date != null ? date : LocalDate.now(clock.withZone(CINEMA_ZONE));
        Instant start = target.atStartOfDay(CINEMA_ZONE).toInstant();
        Instant end = target.plusDays(1).atStartOfDay(CINEMA_ZONE).toInstant();

        Map<String, BigDecimal> byMethod = new LinkedHashMap<>();
        BigDecimal cashTicket = BigDecimal.ZERO;
        BigDecimal onlineGateway = BigDecimal.ZERO;
        BigDecimal refund = BigDecimal.ZERO;

        var rows = jdbcClient.sql("""
                SELECT method, status, COALESCE(SUM(amount), 0) AS total
                FROM payment
                WHERE created_at >= :start AND created_at < :end
                GROUP BY method, status
                """)
                .param("start", java.sql.Timestamp.from(start))
                .param("end", java.sql.Timestamp.from(end))
                .query((rs, rowNum) -> new Object[]{
                        rs.getString("method"),
                        rs.getString("status"),
                        rs.getBigDecimal("total")
                })
                .list();

        for (Object[] r : rows) {
            String method = String.valueOf(r[0]);
            String status = String.valueOf(r[1]);
            BigDecimal amt = (BigDecimal) r[2];
            if ("PAID".equals(status)) {
                byMethod.merge(method, amt, BigDecimal::add);
                if ("CASH".equals(method)) {
                    cashTicket = cashTicket.add(amt);
                } else {
                    onlineGateway = onlineGateway.add(amt);
                }
            } else if ("REFUNDED".equals(status) || "REFUND_PENDING".equals(status)) {
                refund = refund.add(amt);
            }
        }

        List<ComboOrder> combos = comboOrderRepository.findByCreatedAtBetweenOrderByCreatedAtDesc(start, end)
                .stream()
                .filter(o -> o.getSoldChannel() == ComboOrder.SoldChannel.COUNTER)
                .toList();
        BigDecimal cashCombo = BigDecimal.ZERO;
        BigDecimal cardCombo = BigDecimal.ZERO;
        BigDecimal transferCombo = BigDecimal.ZERO;
        for (ComboOrder c : combos) {
            String m = c.getPayMethod() == null ? "CASH" : c.getPayMethod().toUpperCase(Locale.ROOT);
            byMethod.merge("COMBO_" + m, c.getTotalAmount(), BigDecimal::add);
            if ("CASH".equals(m)) cashCombo = cashCombo.add(c.getTotalAmount());
            else if (m.startsWith("CARD")) cardCombo = cardCombo.add(c.getTotalAmount());
            else transferCombo = transferCombo.add(c.getTotalAmount());
        }

        BigDecimal expectedCash = cashTicket.add(cashCombo);
        BigDecimal cardAmount = cardCombo;
        BigDecimal transferAmount = transferCombo.add(onlineGateway);
        BigDecimal netTotal = expectedCash.add(cardAmount).add(transferAmount).subtract(refund);

        List<ShiftCloseDto> recent = reconciliationRepository.findTop20ByOrderByClosedAtDesc().stream()
                .map(this::toDto)
                .toList();

        return new CashflowSummary(
                target, cashTicket, cashCombo, expectedCash, cardAmount, transferAmount,
                onlineGateway, refund, netTotal, byMethod, recent
        );
    }

    @Transactional
    @AuditLog(action = LogConstant.Action.COUNTER_SALE, entity = "SHIFT_RECONCILIATION",
            metadata = "'SHIFT_CLOSE date=' + #request.shiftDate() + ', label=' + #request.shiftLabel()")
    public ShiftCloseDto closeShift(ShiftCloseRequest request, AuthenticatedUser staff) {
        LocalDate date = request.shiftDate() != null ? request.shiftDate() : LocalDate.now(clock.withZone(CINEMA_ZONE));
        String label = request.shiftLabel() == null || request.shiftLabel().isBlank()
                ? "FULL_DAY"
                : request.shiftLabel().trim().toUpperCase(Locale.ROOT);
        BigDecimal counted = request.countedCash() != null ? request.countedCash() : BigDecimal.ZERO;
        CashflowSummary summary = getSummary(date);

        ShiftReconciliation entity = reconciliationRepository
                .findByShiftDateAndShiftLabel(date, label)
                .orElseGet(() -> ShiftReconciliation.builder().shiftDate(date).shiftLabel(label).build());

        entity.setExpectedCash(summary.expectedCash());
        entity.setCountedCash(counted);
        entity.setCashVariance(counted.subtract(summary.expectedCash()));
        entity.setCardAmount(summary.cardAmount());
        entity.setTransferAmount(summary.transferAmount());
        entity.setTicketAmount(summary.cashTicketAmount().add(summary.onlineGatewayAmount()));
        entity.setComboAmount(summary.cashComboAmount().add(summary.cardAmount()));
        entity.setRefundAmount(summary.refundAmount());
        entity.setNotes(request.notes() == null || request.notes().isBlank() ? null : request.notes().trim());
        entity.setClosedBy(staff.getId());
        entity.setClosedAt(Instant.now(clock));

        return toDto(reconciliationRepository.save(entity));
    }

    private ShiftCloseDto toDto(ShiftReconciliation s) {
        return new ShiftCloseDto(
                s.getId(), s.getShiftDate(), s.getShiftLabel(), s.getExpectedCash(),
                s.getCountedCash(), s.getCashVariance(), s.getCardAmount(), s.getTransferAmount(),
                s.getTicketAmount(), s.getComboAmount(), s.getRefundAmount(),
                s.getNotes(), s.getClosedBy(), s.getClosedAt()
        );
    }
}
