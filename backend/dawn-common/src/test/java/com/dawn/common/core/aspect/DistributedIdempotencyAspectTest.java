package com.dawn.common.core.aspect;

import com.dawn.common.core.annotation.DistributedIdempotent;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.exception.ApiException;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpStatus;

import java.lang.reflect.Method;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("DistributedIdempotencyAspect")
class DistributedIdempotencyAspectTest {

    @Mock
    StringRedisTemplate redis;

    @Mock
    ValueOperations<String, String> valueOperations;

    @Mock
    ObjectProvider<MeterRegistry> meterRegistryProvider;

    @Mock
    ProceedingJoinPoint joinPoint;

    @Mock
    MethodSignature methodSignature;

    private DistributedIdempotencyAspect aspect;
    private MeterRegistry registry;

    @SuppressWarnings("unused")
    static class SampleService {
        @DistributedIdempotent(prefix = "idemp:pay:", key = "#reservationId", ttlSeconds = 30, failClosed = true)
        public String pay(String reservationId) {
            return "OK";
        }

        @DistributedIdempotent(prefix = "idemp:voucher:", key = "#reservationId", ttlSeconds = 10, failClosed = false)
        public String applyVoucher(String reservationId) {
            return "APPLIED";
        }
    }

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        lenient().when(meterRegistryProvider.getIfAvailable()).thenReturn(registry);
        lenient().when(redis.opsForValue()).thenReturn(valueOperations);
        lenient().when(joinPoint.getSignature()).thenReturn(methodSignature);
        aspect = new DistributedIdempotencyAspect(redis, meterRegistryProvider);
    }

    @Test
    @DisplayName("first request acquires key, runs target, marks COMPLETED")
    void firstRequest_succeedsAndMarksCompleted() throws Throwable {
        Method m = SampleService.class.getMethod("pay", String.class);
        DistributedIdempotent ann = m.getAnnotation(DistributedIdempotent.class);
        when(methodSignature.getMethod()).thenReturn(m);
        when(joinPoint.getArgs()).thenReturn(new Object[]{"RES-1"});
        when(valueOperations.setIfAbsent("idemp:pay:RES-1", "IN_FLIGHT", Duration.ofSeconds(30))).thenReturn(true);
        when(joinPoint.proceed()).thenReturn("OK");

        Object out = aspect.enforceIdempotency(joinPoint, ann);

        assertThat(out).isEqualTo("OK");
        verify(valueOperations).set("idemp:pay:RES-1", "COMPLETED", Duration.ofSeconds(30));
    }

    @Test
    @DisplayName("duplicate request throws 409 CONFLICT without calling target")
    void duplicateRequest_throws409() throws Throwable {
        Method m = SampleService.class.getMethod("pay", String.class);
        DistributedIdempotent ann = m.getAnnotation(DistributedIdempotent.class);
        when(methodSignature.getMethod()).thenReturn(m);
        when(joinPoint.getArgs()).thenReturn(new Object[]{"RES-1"});
        when(valueOperations.setIfAbsent("idemp:pay:RES-1", "IN_FLIGHT", Duration.ofSeconds(30))).thenReturn(false);

        assertThatThrownBy(() -> aspect.enforceIdempotency(joinPoint, ann))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(api.getErrorCode()).isEqualTo(ErrorCode.CONFLICT_DUPLICATE_REQUEST);
                });
        verify(joinPoint, never()).proceed();
    }

    @Test
    @DisplayName("target exception deletes key so caller can retry")
    void errorDuringExecution_releasesKey() throws Throwable {
        Method m = SampleService.class.getMethod("pay", String.class);
        DistributedIdempotent ann = m.getAnnotation(DistributedIdempotent.class);
        when(methodSignature.getMethod()).thenReturn(m);
        when(joinPoint.getArgs()).thenReturn(new Object[]{"RES-2"});
        when(valueOperations.setIfAbsent("idemp:pay:RES-2", "IN_FLIGHT", Duration.ofSeconds(30))).thenReturn(true);
        when(joinPoint.proceed()).thenThrow(new IllegalStateException("boom"));

        assertThatThrownBy(() -> aspect.enforceIdempotency(joinPoint, ann))
                .isInstanceOf(IllegalStateException.class);
        verify(redis).delete("idemp:pay:RES-2");
    }

    @Test
    @DisplayName("Redis error with failClosed=true throws 503 and increments metric")
    void redisDown_failClosed_throws503() throws Throwable {
        Method m = SampleService.class.getMethod("pay", String.class);
        DistributedIdempotent ann = m.getAnnotation(DistributedIdempotent.class);
        when(methodSignature.getMethod()).thenReturn(m);
        when(joinPoint.getArgs()).thenReturn(new Object[]{"RES-3"});
        when(valueOperations.setIfAbsent(eq("idemp:pay:RES-3"), eq("IN_FLIGHT"), any()))
                .thenThrow(new QueryTimeoutException("Redis down"));

        assertThatThrownBy(() -> aspect.enforceIdempotency(joinPoint, ann))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        assertThat(registry.counter("cineplex.idempotency.redis.error", "prefix", "idemp:pay:", "mode", "fail_closed").count())
                .isEqualTo(1.0);
        verify(joinPoint, never()).proceed();
    }

    @Test
    @DisplayName("Redis error with failClosed=false fails open and proceeds")
    void redisDown_failOpen_proceeds() throws Throwable {
        Method m = SampleService.class.getMethod("applyVoucher", String.class);
        DistributedIdempotent ann = m.getAnnotation(DistributedIdempotent.class);
        when(methodSignature.getMethod()).thenReturn(m);
        when(joinPoint.getArgs()).thenReturn(new Object[]{"RES-4"});
        when(valueOperations.setIfAbsent(eq("idemp:voucher:RES-4"), eq("IN_FLIGHT"), any()))
                .thenThrow(new QueryTimeoutException("Redis down"));
        when(joinPoint.proceed()).thenReturn("APPLIED");

        Object out = aspect.enforceIdempotency(joinPoint, ann);

        assertThat(out).isEqualTo("APPLIED");
        assertThat(registry.counter("cineplex.idempotency.redis.error", "prefix", "idemp:voucher:", "mode", "fail_open").count())
                .isEqualTo(1.0);
    }
}
