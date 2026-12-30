package com.dawn.booking.combo.model;

import com.dawn.common.core.model.AbstractMappedEntity;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;

import java.math.BigDecimal;
import java.time.Instant;

@Hidden
@Entity
@Table(name = "combo_orders")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class ComboOrder extends AbstractMappedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_code", nullable = false, unique = true, length = 32)
    private String orderCode;

    @Version
    @Column(name = "version", nullable = false)
    @Builder.Default
    private Long version = 0L;

    @Column(name = "reservation_id")
    private Long reservationId;

    @Column(name = "user_id")
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "sold_channel", nullable = false, length = 16)
    @Builder.Default
    private SoldChannel soldChannel = SoldChannel.COUNTER;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    @Builder.Default
    private Status status = Status.CONFIRMED;

    @Column(name = "pay_method", length = 20)
    private String payMethod;

    @Column(name = "customer_name", length = 120)
    private String customerName;

    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "collected_at")
    private Instant collectedAt;

    @Column(name = "collected_by")
    private Long collectedBy;

    public enum SoldChannel {
        ONLINE,
        COUNTER
    }

    public enum Status {
        CONFIRMED,
        COLLECTED
    }
}
