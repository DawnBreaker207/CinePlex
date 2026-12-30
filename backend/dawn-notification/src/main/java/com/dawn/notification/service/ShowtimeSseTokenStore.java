package com.dawn.notification.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Multi-instance CSPRNG showtime-bound SSE token store (no JWT in EventSource URLs).
 * Stores tokens in Redis with TTL so tokens issued on Node A validate cleanly on Node B.
 * Falls back to local memory only in unit tests or when Redis is temporarily unreachable.
 */
@Component
public class ShowtimeSseTokenStore {

    public static final Duration DEFAULT_TTL = Duration.ofSeconds(30);
    private static final String KEY_PREFIX = "sse:tok:";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final HexFormat HEX = HexFormat.of();

    private final Clock clock;
    private final Duration ttl;
    private final StringRedisTemplate stringRedisTemplate;
    private final Map<String, TokenEntry> localFallback = new ConcurrentHashMap<>();
    private volatile Instant nextPrune = Instant.EPOCH;

    private record TokenEntry(Long showtimeId, Long userId, Instant expiresAt) {}

    @Autowired
    public ShowtimeSseTokenStore(Clock clock,
                                 @Autowired(required = false) StringRedisTemplate stringRedisTemplate) {
        this(clock, DEFAULT_TTL, stringRedisTemplate);
    }

    ShowtimeSseTokenStore(Clock clock) {
        this(clock, DEFAULT_TTL, null);
    }

    ShowtimeSseTokenStore(Clock clock, Duration ttl) {
        this(clock, ttl, null);
    }

    ShowtimeSseTokenStore(Clock clock, Duration ttl, StringRedisTemplate stringRedisTemplate) {
        this.clock = clock;
        this.ttl = ttl == null || ttl.isZero() || ttl.isNegative() ? DEFAULT_TTL : ttl;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    public String issue(Long showtimeId, Long userId) {
        byte[] buf = new byte[24];
        RANDOM.nextBytes(buf);
        String token = HEX.formatHex(buf);
        String value = showtimeId + ":" + (userId == null ? "" : userId);
        if (stringRedisTemplate != null) {
            try {
                stringRedisTemplate.opsForValue().set(KEY_PREFIX + token, value, ttl);
                return token;
            } catch (RuntimeException ignored) {
                // Fall back to local memory when Redis is temporarily unreachable.
            }
        }
        Instant now = Instant.now(clock);
        if (!now.isBefore(nextPrune)) {
            localFallback.entrySet().removeIf(e -> !now.isBefore(e.getValue().expiresAt()));
            nextPrune = now.plus(ttl);
        }
        localFallback.put(token, new TokenEntry(showtimeId, userId, now.plus(ttl)));
        return token;
    }

    public boolean validate(String token, Long showtimeId) {
        if (token == null || token.isBlank() || showtimeId == null) {
            return false;
        }
        if (stringRedisTemplate != null) {
            try {
                String value = stringRedisTemplate.opsForValue().get(KEY_PREFIX + token);
                if (value != null) {
                    int sep = value.indexOf(':');
                    String storedShowtime = sep >= 0 ? value.substring(0, sep) : value;
                    return showtimeId.toString().equals(storedShowtime);
                }
                return false;
            } catch (RuntimeException ignored) {
                // Fall back to local memory check if Redis is unreachable.
            }
        }
        TokenEntry entry = localFallback.get(token);
        if (entry == null) {
            return false;
        }
        if (!Instant.now(clock).isBefore(entry.expiresAt())) {
            localFallback.remove(token);
            return false;
        }
        return showtimeId.equals(entry.showtimeId());
    }

    public long getTtlSeconds() {
        return ttl.toSeconds();
    }

    int size() {
        return localFallback.size();
    }
}
