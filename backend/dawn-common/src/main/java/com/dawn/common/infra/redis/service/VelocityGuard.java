package com.dawn.common.infra.redis.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * Atomic Redis Lua velocity guard shared by anti-abuse hooks.
 * Fails open on Redis errors and increments a dedicated Micrometer counter for alerting.
 */
@Component
@Slf4j
public class VelocityGuard {

    static final DefaultRedisScript<Long> INCR_WITH_EXPIRE = new DefaultRedisScript<>(
            """
            local c = redis.call('INCR', KEYS[1])
            if c == 1 then
                redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1]))
            end
            return c
            """,
            Long.class);

    private final StringRedisTemplate stringRedisTemplate;
    private final Counter failOpenCounter;

    @Autowired
    public VelocityGuard(StringRedisTemplate stringRedisTemplate, MeterRegistry meterRegistry) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.failOpenCounter = Counter.builder("cineplex.redis.velocity.fail_open")
                .description("Number of times VelocityGuard failed open due to Redis unavailability")
                .register(meterRegistry);
    }

    public VelocityGuard(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.failOpenCounter = null;
    }

    public boolean tryAcquire(String key, int maxHits, Duration window) {
        if (key == null || key.isBlank() || maxHits <= 0 || window == null || window.isZero() || window.isNegative()) {
            return true;
        }
        long windowSeconds = Math.max(1L, window.toSeconds());
        try {
            Long count = stringRedisTemplate.execute(
                    INCR_WITH_EXPIRE,
                    List.of(key),
                    String.valueOf(windowSeconds));
            if (count == null) {
                return true;
            }
            return count <= maxHits;
        } catch (RuntimeException e) {
            if (failOpenCounter != null) {
                failOpenCounter.increment();
            }
            log.warn("Velocity check fail-open for key {}", key, e);
            return true;
        }
    }
}
