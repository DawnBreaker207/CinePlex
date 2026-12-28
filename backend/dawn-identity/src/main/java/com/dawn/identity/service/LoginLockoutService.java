package com.dawn.identity.service;

import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.exception.wrapper.InvalidRequestException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;

/**
 * Atomic Redis Lua login lockout guard per normalized account identifier.
 * Fails open when Redis is unavailable to avoid locking out all users.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LoginLockoutService {

    static final int MAX_ATTEMPTS = 5;
    static final Duration WINDOW = Duration.ofMinutes(15);
    static final String KEY_PREFIX = "login:fail:";

    private static final DefaultRedisScript<Long> INCR_WITH_EXPIRE = new DefaultRedisScript<>(
            """
            local c = redis.call('INCR', KEYS[1])
            if c == 1 then
                redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1]))
            end
            return c
            """,
            Long.class);

    private final StringRedisTemplate stringRedisTemplate;

    public void checkAllowed(String identifier) {
        try {
            String raw = stringRedisTemplate.opsForValue().get(KEY_PREFIX + identifier);
            if (raw != null && Long.parseLong(raw) >= MAX_ATTEMPTS) {
                throw new InvalidRequestException(ErrorCode.LOGIN_TOO_MANY_ATTEMPTS);
            }
        } catch (InvalidRequestException e) {
            throw e;
        } catch (RuntimeException e) {
            log.warn("Login lockout check fail-open for {}", identifier, e);
        }
    }

    public void recordFailure(String identifier) {
        try {
            stringRedisTemplate.execute(
                    INCR_WITH_EXPIRE,
                    List.of(KEY_PREFIX + identifier),
                    String.valueOf(WINDOW.toSeconds()));
        } catch (RuntimeException e) {
            log.warn("Login lockout recordFailure fail-open for {}", identifier, e);
        }
    }

    public void clearFailures(String identifier) {
        try {
            stringRedisTemplate.delete(KEY_PREFIX + identifier);
        } catch (RuntimeException e) {
            log.warn("Login lockout clearFailures fail-open for {}", identifier, e);
        }
    }
}
