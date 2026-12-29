package com.dawn.common.infra.redis.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Lightweight two-tier L1 (Caffeine in-process) + L2 (Redis) read-through cache helper
 * for ultra-hot read-mostly reference data (theaters, active movies, JWKS public metadata).
 */
@Component
public class TwoTierCache {

    private static final Duration L1_TTL = Duration.ofSeconds(30);
    private static final long L1_MAX_SIZE = 1000L;

    private final Cache<String, Object> l1Cache = Caffeine.newBuilder()
            .expireAfterWrite(L1_TTL)
            .maximumSize(L1_MAX_SIZE)
            .build();
    private final RedisService redisService;

    public TwoTierCache(RedisService redisService) {
        this.redisService = redisService;
    }

    public <T> Optional<T> getOrLoad(String key, Class<T> type, Duration l2Ttl, Supplier<T> loader) {
        Object local = l1Cache.getIfPresent(key);
        if (type.isInstance(local)) {
            return Optional.of(type.cast(local));
        }
        try {
            Object remote = redisService.get(key);
            if (type.isInstance(remote)) {
                l1Cache.put(key, remote);
                return Optional.of(type.cast(remote));
            }
        } catch (RuntimeException ignored) {
            // Fall through to DB loader when Redis is unavailable.
        }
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

    public void evict(String key) {
        l1Cache.invalidate(key);
        try {
            redisService.delete(key);
        } catch (RuntimeException ignored) {
            // Ignore Redis eviction failure.
        }
    }
}
