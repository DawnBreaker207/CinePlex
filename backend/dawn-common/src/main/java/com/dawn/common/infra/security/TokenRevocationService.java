package com.dawn.common.infra.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Immediate Access Token revocation blocklist keyed by {@code auth:revoked:sub:{userId}}.
 * Stores the epoch-millisecond revocation timestamp with TTL equal to the access token lifetime.
 * Any access token whose {@code iat} is before the stored timestamp is immediately rejected.
 */
@Service
@Slf4j
public class TokenRevocationService {

    static final String KEY_PREFIX = "auth:revoked:sub:";

    private final StringRedisTemplate stringRedisTemplate;
    private final Clock clock;
    private final Duration accessTokenTtl;

    public TokenRevocationService(
            StringRedisTemplate stringRedisTemplate,
            Clock clock,
            @Value("${dawn.app.jwtExpirationsMs:900000}") long accessTokenExpirationMs) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.clock = clock;
        this.accessTokenTtl = Duration.ofMillis(Math.max(60_000L, accessTokenExpirationMs));
    }

    public void revokeUser(Long userId) {
        if (userId == null) {
            return;
        }
        revokeSubject(String.valueOf(userId));
    }

    public void revokeSubject(String subject) {
        if (subject == null || subject.isBlank()) {
            return;
        }
        long revokedAtMillis = clock.instant().toEpochMilli();
        try {
            stringRedisTemplate.opsForValue().set(
                    KEY_PREFIX + subject,
                    String.valueOf(revokedAtMillis),
                    accessTokenTtl);
        } catch (RuntimeException e) {
            log.warn("Failed to record token revocation in Redis for subject {}", subject, e);
        }
    }

    public boolean isRevoked(Long userId, String username, Instant issuedAt) {
        if (issuedAt == null) {
            return false;
        }
        if (userId != null && isSubjectRevoked(String.valueOf(userId), issuedAt)) {
            return true;
        }
        return username != null && !username.isBlank() && isSubjectRevoked(username, issuedAt);
    }

    private boolean isSubjectRevoked(String subject, Instant issuedAt) {
        try {
            String raw = stringRedisTemplate.opsForValue().get(KEY_PREFIX + subject);
            if (raw == null || raw.isBlank()) {
                return false;
            }
            long revokedAtMillis = Long.parseLong(raw.trim());
            // JWT `iat` has second precision; compare strictly against epoch seconds floor.
            return issuedAt.toEpochMilli() < (revokedAtMillis - 1000L)
                    || (issuedAt.getEpochSecond() < (revokedAtMillis / 1000L));
        } catch (RuntimeException e) {
            log.warn("Token revocation check fail-open for subject {}", subject, e);
            return false;
        }
    }
}
