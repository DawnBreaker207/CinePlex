package com.dawn.booking.service;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Real Redis Lua contention test (A1 / A3): runs production {@code lock_seat.lua} and
 * {@code unlock_seat.lua} against a real {@code redis:7-alpine} container.
 * Run with {@code mvn test -Pintegration -pl dawn-booking -Dtest=SeatHoldLuaRaceIT}.
 */
@Tag("integration")
@DisplayName("A1: Real Redis Lua Seat Hold Race Integration Test")
class SeatHoldLuaRaceIT {

    private static GenericContainer<?> redis;
    private static LettuceConnectionFactory factory;
    private static StringRedisTemplate template;
    private static DefaultRedisScript<List> lockScript;
    private static DefaultRedisScript<Long> unlockScript;

    @BeforeAll
    static void startRedis() {
        redis = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
                .withExposedPorts(6379)
                .waitingFor(Wait.forLogMessage(".*Ready to accept connections.*", 1));
        redis.start();

        factory = new LettuceConnectionFactory(
                new RedisStandaloneConfiguration(redis.getHost(), redis.getMappedPort(6379)));
        factory.afterPropertiesSet();
        template = new StringRedisTemplate(factory);
        template.afterPropertiesSet();

        lockScript = new DefaultRedisScript<>();
        lockScript.setLocation(new ClassPathResource("script/lock_seat.lua"));
        lockScript.setResultType(List.class);

        unlockScript = new DefaultRedisScript<>();
        unlockScript.setLocation(new ClassPathResource("script/unlock_seat.lua"));
        unlockScript.setResultType(Long.class);
    }

    @AfterAll
    static void stopRedis() {
        if (factory != null) {
            factory.destroy();
        }
        if (redis != null) {
            redis.stop();
        }
    }

    @Test
    @DisplayName("A1: 30 distinct users racing the same seat allow EXACTLY ONE winner")
    void thirtyConcurrentUsersAllowExactlyOneWinner() throws InterruptedException {
        String key = "seat:lock:it-race-1";
        template.delete(key);

        int threads = 30;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicInteger winners = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();

        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            for (int i = 0; i < threads; i++) {
                final String owner = "res-user-" + i + ":" + (System.currentTimeMillis() + i);
                pool.submit(() -> {
                    ready.countDown();
                    try {
                        start.await();
                        List<?> res = template.execute(lockScript, List.of(key), owner, "60");
                        if (res != null && !res.isEmpty() && Long.valueOf(1L).equals(res.getFirst())) {
                            winners.incrementAndGet();
                        } else {
                            conflicts.incrementAndGet();
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                });
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
        }

        assertThat(winners.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(threads - 1);
    }

    @Test
    @DisplayName("A2: Newer epoch from a different owner must NEVER steal or unlock an active hold")
    void differentOwnerCannotStealOrUnlockWithNewerEpoch() {
        String key = "seat:lock:it-owner-guard";
        template.delete(key);

        List<?> aliceLock = template.execute(lockScript, List.of(key), "alice:1000", "60");
        assertThat(aliceLock).hasSize(1);
        assertThat(aliceLock.getFirst()).isEqualTo(1L);

        // Bob tries to steal with a newer epoch -> MUST be rejected (returns 0).
        List<?> bobSteal = template.execute(lockScript, List.of(key), "bob:9999999", "60");
        assertThat(bobSteal).isNotEmpty();
        assertThat(bobSteal.getFirst()).isEqualTo(0L);

        // Bob tries to unlock Alice's seat -> MUST be rejected (returns 0).
        assertThat(template.execute(unlockScript, List.of(key), "bob")).isEqualTo(0L);

        // Alice refreshes with newer epoch -> MUST succeed (returns 1).
        List<?> aliceRefresh = template.execute(lockScript, List.of(key), "alice:2000", "60");
        assertThat(aliceRefresh).hasSize(1);
        assertThat(aliceRefresh.getFirst()).isEqualTo(1L);

        // Alice unlocks cleanly -> returns 1 and key disappears.
        assertThat(template.execute(unlockScript, List.of(key), "alice")).isEqualTo(1L);
        assertThat(template.hasKey(key)).isFalse();
    }
}
