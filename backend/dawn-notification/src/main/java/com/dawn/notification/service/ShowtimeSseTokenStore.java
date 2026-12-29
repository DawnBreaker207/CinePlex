package com.dawn.notification.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Short-lived CSPRNG showtime-bound SSE token store (no JWT in EventSource URLs).
 * Reusable until expiry so flaky mobile EventSource reconnects succeed within the window.
 */
@Component
public class ShowtimeSseTokenStore {

    public static final Duration DEFAULT_TTL = Duration.ofSeconds(30);

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final HexFormat HEX = HexFormat.of();

    private final Clock clock;
    private final Duration ttl;
    private final Map<String, TokenEntry> tokens = new ConcurrentHashMap<>();
    private volatile Instant nextPrune = Instant.EPOCH;

    private record TokenEntry(Long showtimeId, Long userId, Instant expiresAt) {}

    @Autowired
    public ShowtimeSseTokenStore(Clock clock) {
        this(clock, DEFAULT_TTL);
    }

    ShowtimeSseTokenStore(Clock clock, Duration ttl) {
        this.clock = clock;
        this.ttl = ttl == null || ttl.isZero() || ttl.isNegative() ? DEFAULT_TTL : ttl;
    }

    public String issue(Long showtimeId, Long userId) {
        byte[] buf = new byte[24];
        RANDOM.nextBytes(buf);
        String token = HEX.formatHex(buf);
        Instant now = Instant.now(clock);
        if (!now.isBefore(nextPrune)) {
            tokens.entrySet().removeIf(e -> !now.isBefore(e.getValue().expiresAt()));
            nextPrune = now.plus(ttl);
        }
        tokens.put(token, new TokenEntry(showtimeId, userId, now.plus(ttl)));
        return token;
    }

    public boolean validate(String token, Long showtimeId) {
        if (token == null || token.isBlank() || showtimeId == null) {
            return false;
        }
        TokenEntry entry = tokens.get(token);
        if (entry == null) {
            return false;
        }
        if (!Instant.now(clock).isBefore(entry.expiresAt())) {
            tokens.remove(token);
            return false;
        }
        return showtimeId.equals(entry.showtimeId());
    }

    public long getTtlSeconds() {
        return ttl.toSeconds();
    }

    int size() {
        return tokens.size();
    }
}
