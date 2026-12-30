package com.dawn.common.infra.redis;

import com.dawn.common.infra.redis.service.VelocityGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("VelocityGuard")
class VelocityGuardTest {

    @Mock
    StringRedisTemplate stringRedisTemplate;

    VelocityGuard guard;

    @BeforeEach
    void setUp() {
        guard = new VelocityGuard(stringRedisTemplate);
    }

    @Nested
    @DisplayName("tryAcquire")
    class TryAcquire {

        @Test
        @DisplayName("under limit -> allow via atomic Lua script")
        void underLimit_allow() {
            when(stringRedisTemplate.execute(any(RedisScript.class), eq(List.of("k")), eq("600")))
                    .thenReturn(1L);

            assertThat(guard.tryAcquire("k", 5, Duration.ofMinutes(10))).isTrue();
            verify(stringRedisTemplate).execute(any(RedisScript.class), eq(List.of("k")), eq("600"));
        }

        @Test
        @DisplayName("over limit -> deny")
        void overLimit_deny() {
            when(stringRedisTemplate.execute(any(RedisScript.class), eq(List.of("k")), eq("600")))
                    .thenReturn(6L);

            assertThat(guard.tryAcquire("k", 5, Duration.ofMinutes(10))).isFalse();
        }

        @Test
        @DisplayName("Redis down -> fail-open allow")
        void redisDown_failOpen() {
            when(stringRedisTemplate.execute(any(RedisScript.class), any(), any()))
                    .thenThrow(new RuntimeException("down"));

            assertThat(guard.tryAcquire("k", 5, Duration.ofMinutes(10))).isTrue();
        }
    }
}
