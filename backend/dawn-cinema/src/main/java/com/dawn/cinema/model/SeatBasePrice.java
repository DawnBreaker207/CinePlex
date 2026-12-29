package com.dawn.cinema.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "seat_base_prices")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class SeatBasePrice {

    @Id
    @Column(name = "seat_type", nullable = false, length = 32)
    private String seatType;

    @Column(name = "price", nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
