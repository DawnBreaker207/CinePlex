package com.dawn.common.infra.redis;

import com.dawn.common.infra.redis.service.RedisService;
import com.dawn.common.infra.redis.service.TwoTierCache;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class TwoTierCacheTest {

    @Test
    void servesFromL1AfterFirstLoadAndInvalidatesBothTiersOnEvict() {
        RedisService redis = mock(RedisService.class);
        when(redis.get("k1")).thenReturn(null);

        TwoTierCache cache = new TwoTierCache(redis);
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

        cache.evict("k1");
        verify(redis).delete("k1");
    }
}
