package com.dawn.booking.model;

import com.dawn.common.core.model.AbstractMappedEntity;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;

import java.math.BigDecimal;

@Entity
@Table(name = "ticket")
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class Ticket extends AbstractMappedEntity {
    @EqualsAndHashCode.Include

    @ToString.Include

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @Column(name = "reservation_id", nullable = false)
    private Long reservationId;

    @Column(name = "seat_instance_id", nullable = false)
    private Long seatInstanceId;

    @Column(name = "seat_label", length = 16)
    private String seatLabel;

    @Column(name = "ticket_type")
    private String ticketType;

    @Column(name = "price")
    private BigDecimal price;
}
