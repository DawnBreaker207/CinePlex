package com.dawn.booking.model;

import com.dawn.common.core.model.AbstractMappedEntity;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "shift_reconciliation")
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class ShiftReconciliation extends AbstractMappedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    @ToString.Include
    private Long id;

    @Column(name = "shift_date", nullable = false)
    private LocalDate shiftDate;

    @Column(name = "shift_label", nullable = false, length = 20)
    @Builder.Default
    private String shiftLabel = "FULL_DAY";

    @Column(name = "expected_cash", nullable = false, precision = 14, scale = 2)
    private BigDecimal expectedCash;

    @Column(name = "counted_cash", nullable = false, precision = 14, scale = 2)
    private BigDecimal countedCash;

    @Column(name = "cash_variance", nullable = false, precision = 14, scale = 2)
    private BigDecimal cashVariance;

    @Column(name = "card_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal cardAmount;

    @Column(name = "transfer_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal transferAmount;

    @Column(name = "ticket_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal ticketAmount;

    @Column(name = "combo_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal comboAmount;

    @Column(name = "refund_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal refundAmount;

    @Column(name = "notes", length = 500)
    private String notes;

    @Column(name = "closed_by", nullable = false)
    private Long closedBy;

    @Column(name = "closed_at", nullable = false)
    private Instant closedAt;
}
