package com.dawn.identity.model;

import com.dawn.common.core.model.AbstractMappedEntity;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.time.Instant;
import java.time.Clock;


@Entity
@Table(name = "refresh_token")
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class RefreshToken extends AbstractMappedEntity {
    @EqualsAndHashCode.Include

    @ToString.Include

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "token_hash")
    private String tokenHash;

    @Column(name = "expiry_date")
    private Instant expiryDate;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "user_agent", length = 512)
    private String userAgent;

    @Column(name = "ip_address", length = 64)
    private String ipAddress;

    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    // In-memory only (never persisted) â€” the value to put in the refresh cookie.
    @Transient
    private String rawToken;

    public boolean isRevoked() {
        return revokedAt != null;
    }

    public boolean isExpired(Clock clock) {
        return expiryDate.isBefore(Instant.now(clock));
    }
}
