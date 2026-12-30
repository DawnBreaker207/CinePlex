package com.dawn.booking.model;

import com.dawn.common.core.model.AbstractMappedEntity;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;

import java.time.Instant;

@Entity
@Table(name = "showtime_waitlist")
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class ShowtimeWaitlist extends AbstractMappedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    @ToString.Include
    private Long id;

    @Column(name = "showtime_id", nullable = false)
    private Long showtimeId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "email", nullable = false)
    private String email;

    @Column(name = "seat_count", nullable = false)
    @Builder.Default
    private Integer seatCount = 1;

    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private String status = "WAITING"; // WAITING, NOTIFIED, CANCELED

    @Column(name = "notified_at")
    private Instant notifiedAt;
}
