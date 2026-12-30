package com.dawn.common.infra.redis;

import com.dawn.common.infra.redis.service.RedisService;
import com.dawn.common.infra.redis.service.TwoTierCache;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class TwoTierCacheTest {

    @Test
    void servesFromL1AfterFirstLoadAndBroadcastsEvictionAcrossNodes() {
        RedisService redis = mock(RedisService.class);
        when(redis.get("k1")).thenReturn(null);

        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        TwoTierCache cache = new TwoTierCache(redis);
        cache.setMeterRegistry(registry);
        AtomicInteger loads = new AtomicInteger(0);

        var first = cache.getOrLoad("k1", String.class, Duration.ofMinutes(5), () -> {
            loads.incrementAndGet();
            return "val1";
        });
        var second = cache.getOrLoad("k1", String.class, Duration.ofMinutes(5), () -> {
            loads.incrementAndGet();
            return "val2";
        });

        assertThat(first).contains("val1");
        assertThat(second).contains("val1");
        assertThat(loads.get()).isEqualTo(1);
        assertThat(registry.counter("cineplex.cache.requests", "result", "miss").count()).isEqualTo(1.0);
        assertThat(registry.counter("cineplex.cache.requests", "result", "l1_hit").count()).isEqualTo(1.0);

        cache.evict("k1");
        verify(redis).delete("k1");
        verify(redis).publish(TwoTierCache.INVALIDATION_CHANNEL, "k1");
    }

    @Test
    void invalidateLocalDropsOnlyL1SoPeerEvictionReloadsFromRemote() {
        RedisService redis = mock(RedisService.class);
        when(redis.get("k2")).thenReturn(null, "fresh-from-peer");

        TwoTierCache cache = new TwoTierCache(redis);
        assertThat(cache.getOrLoad("k2", String.class, Duration.ofMinutes(5), () -> "old")).contains("old");

        cache.invalidateLocal("k2");
        assertThat(cache.getOrLoad("k2", String.class, Duration.ofMinutes(5), () -> "db-fallback"))
                .contains("fresh-from-peer");
    }

    record SampleEntry(String seatType, BigDecimal price) {}

    @Test
    void coercesUntypedRedisJsonIntoTypedArrayRecord() {
        RedisService redis = mock(RedisService.class);
        when(redis.get("prices")).thenReturn(List.of(Map.of("seatType", "VIP", "price", 120000)));

        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        TwoTierCache cache = new TwoTierCache(redis);
        cache.setObjectMapper(new ObjectMapper());
        cache.setMeterRegistry(registry);

        var loaded = cache.getOrLoad("prices", SampleEntry[].class, Duration.ofMinutes(5), () -> {
            throw new AssertionError("Should hit L2 Redis cache instead of DB loader");
        });

        assertThat(loaded).isPresent();
        assertThat(loaded.get()).containsExactly(new SampleEntry("VIP", new BigDecimal("120000")));
        assertThat(registry.counter("cineplex.cache.requests", "result", "l2_hit").count()).isEqualTo(1.0);
    }
}
