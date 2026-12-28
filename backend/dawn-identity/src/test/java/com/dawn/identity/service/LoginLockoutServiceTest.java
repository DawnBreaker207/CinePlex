package com.dawn.identity.service;

import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.exception.wrapper.InvalidRequestException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("LoginLockoutService")
class LoginLockoutServiceTest {

    @Mock
    StringRedisTemplate stringRedisTemplate;

    @Mock
    ValueOperations<String, String> valueOperations;

    @InjectMocks
    LoginLockoutService service;

    @Test
    @DisplayName("below threshold -> allowed")
    void belowThreshold_allowed() {
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("login:fail:user@test.com")).thenReturn("4");

        assertThatCode(() -> service.checkAllowed("user@test.com")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("at or above threshold -> throws LOGIN_TOO_MANY_ATTEMPTS")
    void atThreshold_blocked() {
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("login:fail:user@test.com")).thenReturn("5");

        assertThatThrownBy(() -> service.checkAllowed("user@test.com"))
                .isInstanceOf(InvalidRequestException.class)
                .matches(e -> ((InvalidRequestException) e).getErrorCode() == ErrorCode.LOGIN_TOO_MANY_ATTEMPTS);
    }

    @Test
    @DisplayName("Redis error -> fail-open")
    void redisError_failOpen() {
        when(stringRedisTemplate.opsForValue()).thenThrow(new RuntimeException("Redis down"));

        assertThatCode(() -> service.checkAllowed("user@test.com")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("recordFailure executes atomic Lua script with 900s TTL")
    void recordFailure_executesLua() {
        service.recordFailure("user@test.com");

        verify(stringRedisTemplate).execute(
                any(RedisScript.class),
                eq(List.of("login:fail:user@test.com")),
                eq("900"));
    }

    @Test
    @DisplayName("clearFailures deletes lockout key")
    void clearFailures_deletesKey() {
        service.clearFailures("user@test.com");

        verify(stringRedisTemplate).delete("login:fail:user@test.com");
    }
}
