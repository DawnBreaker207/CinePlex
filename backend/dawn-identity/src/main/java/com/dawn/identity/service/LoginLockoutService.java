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
 * Dual Account + IP atomic Redis Lua login lockout guard.
 * Account threshold: 5 attempts / 15m; IP threshold: 15 attempts (3x) / 15m.
 * Fails open when Redis is unavailable to avoid locking out all users.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LoginLockoutService {

    static final int MAX_ATTEMPTS = 5;
    static final int MAX_IP_ATTEMPTS = MAX_ATTEMPTS * 3;
    static final Duration WINDOW = Duration.ofMinutes(15);
    static final String KEY_PREFIX = "login:fail:";
    static final String IP_KEY_PREFIX = "login:fail:ip:";

    private static final DefaultRedisScript<Long> DUAL_INCR_WITH_EXPIRE = new DefaultRedisScript<>(
            """
            local c1 = redis.call('INCR', KEYS[1])
            if c1 == 1 then
                redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1]))
            end
            if KEYS[2] then
                local c2 = redis.call('INCR', KEYS[2])
                if c2 == 1 then
                    redis.call('EXPIRE', KEYS[2], tonumber(ARGV[1]))
                end
            end
            return c1
            """,
            Long.class);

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
        checkAllowed(identifier, null);
    }

    public void checkAllowed(String identifier, String clientIp) {
        try {
            var ops = stringRedisTemplate.opsForValue();
            String accountRaw = ops.get(KEY_PREFIX + identifier);
            if (accountRaw != null && Long.parseLong(accountRaw) >= MAX_ATTEMPTS) {
                throw new InvalidRequestException(ErrorCode.LOGIN_TOO_MANY_ATTEMPTS);
            }
            if (clientIp != null && !clientIp.isBlank()) {
                String ipRaw = ops.get(IP_KEY_PREFIX + clientIp);
                if (ipRaw != null && Long.parseLong(ipRaw) >= MAX_IP_ATTEMPTS) {
                    throw new InvalidRequestException(ErrorCode.LOGIN_TOO_MANY_ATTEMPTS);
                }
            }
        } catch (InvalidRequestException e) {
            throw e;
        } catch (RuntimeException e) {
            log.warn("Login lockout check fail-open for {}", identifier, e);
        }
    }

    public void recordFailure(String identifier) {
        recordFailure(identifier, null);
    }

    public void recordFailure(String identifier, String clientIp) {
        try {
            String ttl = String.valueOf(WINDOW.toSeconds());
            if (clientIp != null && !clientIp.isBlank()) {
                stringRedisTemplate.execute(
                        DUAL_INCR_WITH_EXPIRE,
                        List.of(KEY_PREFIX + identifier, IP_KEY_PREFIX + clientIp),
                        ttl);
            } else {
                stringRedisTemplate.execute(
                        INCR_WITH_EXPIRE,
                        List.of(KEY_PREFIX + identifier),
                        ttl);
            }
        } catch (RuntimeException e) {
            log.warn("Login lockout recordFailure fail-open for {}", identifier, e);
        }
    }

    public void clearFailures(String identifier) {
        clearFailures(identifier, null);
    }

    public void clearFailures(String identifier, String clientIp) {
        try {
            stringRedisTemplate.delete(KEY_PREFIX + identifier);
            // Only clear account failures on success; IP counter decays naturally to stop credential stuffing.
        } catch (RuntimeException e) {
            log.warn("Login lockout clearFailures fail-open for {}", identifier, e);
        }
    }
}
