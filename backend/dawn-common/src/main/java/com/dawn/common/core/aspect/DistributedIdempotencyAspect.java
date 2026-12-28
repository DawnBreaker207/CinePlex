package com.dawn.common.core.aspect;

import com.dawn.common.core.annotation.DistributedIdempotent;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.exception.ApiException;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.time.Duration;

/**
 * Distributed idempotency guard backed by Redis {@code SET NX EX}.
 * Runs outside {@code @Transactional} ({@code @Order(5)}) to avoid holding DB locks on duplicates.
 */
@Slf4j
@Aspect
@Component
@Order(5)
@RequiredArgsConstructor
public class DistributedIdempotencyAspect {

    private final StringRedisTemplate redis;
    private final ObjectProvider<MeterRegistry> meterRegistryProvider;
    private final ExpressionParser parser = new SpelExpressionParser();
    private final ParameterNameDiscoverer paramDiscoverer = new DefaultParameterNameDiscoverer();

    @Around("@annotation(idempotent)")
    public Object enforceIdempotency(ProceedingJoinPoint joinPoint, DistributedIdempotent idempotent) throws Throwable {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();

        String resolvedKey = resolveSpelKey(method, joinPoint.getArgs(), idempotent.key());
        if (resolvedKey == null || resolvedKey.isBlank()) {
            return joinPoint.proceed();
        }

        String fullRedisKey = idempotent.prefix() + resolvedKey;
        Duration ttl = Duration.ofSeconds(idempotent.ttlSeconds());

        Boolean acquired;
        try {
            acquired = redis.opsForValue().setIfAbsent(fullRedisKey, "IN_FLIGHT", ttl);
        } catch (DataAccessException ex) {
            recordRedisError(idempotent.prefix(), idempotent.failClosed());
            if (idempotent.failClosed()) {
                log.error("Idempotency Redis error (fail-closed) for key {}", fullRedisKey, ex);
                throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE_IDEMPOTENCY, HttpStatus.SERVICE_UNAVAILABLE);
            }
            log.warn("Idempotency Redis error (fail-open) for key {}", fullRedisKey, ex);
            return joinPoint.proceed();
        }

        if (Boolean.FALSE.equals(acquired)) {
            log.warn("Duplicate request blocked for idempotency key: {}", fullRedisKey);
            throw new ApiException(ErrorCode.CONFLICT_DUPLICATE_REQUEST, HttpStatus.CONFLICT);
        }

        try {
            Object result = joinPoint.proceed();
            try {
                redis.opsForValue().set(fullRedisKey, "COMPLETED", ttl);
            } catch (DataAccessException ex) {
                log.warn("Failed to mark idempotency key COMPLETED for {}", fullRedisKey, ex);
            }
            return result;
        } catch (Throwable t) {
            try {
                redis.delete(fullRedisKey);
            } catch (DataAccessException ex) {
                log.warn("Failed to release idempotency key {} after error", fullRedisKey, ex);
            }
            throw t;
        }
    }

    private void recordRedisError(String prefix, boolean failClosed) {
        MeterRegistry registry = meterRegistryProvider.getIfAvailable();
        if (registry != null) {
            registry.counter(
                    "cineplex.idempotency.redis.error",
                    "prefix", prefix,
                    "mode", failClosed ? "fail_closed" : "fail_open"
            ).increment();
        }
    }

    private String resolveSpelKey(Method method, Object[] args, String spelExpression) {
        if (spelExpression == null || spelExpression.isBlank()) {
            return null;
        }

        StandardEvaluationContext context = new StandardEvaluationContext();
        String[] paramNames = paramDiscoverer.getParameterNames(method);
        if (paramNames != null) {
            for (int i = 0; i < paramNames.length && i < args.length; i++) {
                context.setVariable(paramNames[i], args[i]);
            }
        }

        Expression expression = parser.parseExpression(spelExpression);
        Object value = expression.getValue(context);
        return value != null ? value.toString() : null;
    }
}
