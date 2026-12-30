package com.dawn.identity.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "notification_preferences")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class NotificationPreference {

    @Id
    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "marketing_email", nullable = false)
    private Boolean marketingEmail = false;

    @Column(name = "promo_push", nullable = false)
    private Boolean promoPush = false;

    @Column(name = "booking_reminder", nullable = false)
    private Boolean bookingReminder = true;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
