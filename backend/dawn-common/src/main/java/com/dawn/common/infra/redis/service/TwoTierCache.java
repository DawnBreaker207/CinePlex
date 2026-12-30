package com.dawn.common.infra.redis.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.IntStream;

/**
 * Multi-instance two-tier L1 (Caffeine) + L2 (Redis) read-through cache with:
 * - Per-key single-flight loading (prevents thundering herd on TTL expiry)
 * - Redis Pub/Sub invalidation channel ({@value #INVALIDATION_CHANNEL}) to keep all nodes' L1 in sync
 * - Optional Micrometer hit/miss metrics ({@code cineplex.cache.requests})
 */
@Component
public class TwoTierCache {

    public static final String INVALIDATION_CHANNEL = "cineplex:cache:evict";
    private static final Duration L1_TTL = Duration.ofSeconds(30);
    private static final long L1_MAX_SIZE = 1000L;
    private static final int LOCK_STRIPES = 64;

    private final Cache<String, Object> l1Cache = Caffeine.newBuilder()
            .expireAfterWrite(L1_TTL)
            .maximumSize(L1_MAX_SIZE)
            .build();
    private final Object[] keyLocks = IntStream.range(0, LOCK_STRIPES)
            .mapToObj(i -> new Object())
            .toArray();
    private final RedisService redisService;
    private MeterRegistry meterRegistry;
    private ObjectMapper objectMapper;

    public TwoTierCache(RedisService redisService) {
        this.redisService = redisService;
    }

    @Autowired(required = false)
    public void setMeterRegistry(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    @Autowired(required = false)
    public void setObjectMapper(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public <T> Optional<T> getOrLoad(String key, Class<T> type, Duration l2Ttl, Supplier<T> loader) {
        Object local = l1Cache.getIfPresent(key);
        if (type.isInstance(local)) {
            record("l1_hit");
            return Optional.of(type.cast(local));
        }

        // Single-flight via striped locks: prevents thundering herd with O(1) lookup, no map churn, and no remove race.
        Object lock = keyLocks[Math.floorMod(key.hashCode(), LOCK_STRIPES)];
        synchronized (lock) {
            Object recheck = l1Cache.getIfPresent(key);
            if (type.isInstance(recheck)) {
                record("l1_hit");
                return Optional.of(type.cast(recheck));
            }
            try {
                Object remote = redisService.get(key);
                T converted = coerce(remote, type);
                if (converted != null) {
                    l1Cache.put(key, converted);
                    record("l2_hit");
                    return Optional.of(converted);
                }
            } catch (RuntimeException ignored) {
                // Fall through to DB loader when Redis is unavailable.
            }
            record("miss");
            T loaded = loader.get();
            if (loaded == null) {
                return Optional.empty();
            }
            l1Cache.put(key, loaded);
            try {
                redisService.set(key, loaded, l2Ttl);
            } catch (RuntimeException ignored) {
                // L1 remains populated.
            }
            return Optional.of(loaded);
        }
    }

    /**
     * Evicts local L1, deletes Redis L2, and broadcasts Pub/Sub invalidation so sibling nodes drop L1 immediately.
     */
    public void evict(String key) {
        l1Cache.invalidate(key);
        try {
            redisService.delete(key);
            redisService.publish(INVALIDATION_CHANNEL, key);
        } catch (RuntimeException ignored) {
            // Ignore Redis eviction failure; L1 TTL bounds staleness.
        }
    }

    /**
     * Called by Redis Pub/Sub subscriber on every node when a peer evicts {@code key}.
     */
    public void invalidateLocal(String key) {
        if (key != null && !key.isBlank()) {
            l1Cache.invalidate(key);
        }
    }

    private <T> T coerce(Object remote, Class<T> type) {
        if (remote == null) {
            return null;
        }
        if (type.isInstance(remote)) {
            return type.cast(remote);
        }
        if (objectMapper == null) {
            return null;
        }
        try {
            return objectMapper.convertValue(remote, type);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private void record(String result) {
        if (meterRegistry != null) {
            meterRegistry.counter("cineplex.cache.requests", "result", result).increment();
        }
    }
}
