package com.dawn.common.infra.resilience;

import io.github.resilience4j.bulkhead.BulkheadConfig;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * Registers standardized Resilience4j CircuitBreaker and Bulkhead instances for all external I/O boundaries.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ResilienceConfig {

    public static final List<String> EXTERNAL_BOUNDARIES = List.of(
            "vnpay", "momo", "vietqr", "storage", "mail", "ai"
    );

    private final CircuitBreakerRegistry circuitBreakerRegistry;
    private final BulkheadRegistry bulkheadRegistry;

    @PostConstruct
    void initExternalBoundaries() {
        CircuitBreakerConfig externalDefaults = CircuitBreakerConfig.custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50.0f)
                .waitDurationInOpenState(Duration.ofSeconds(30))
                .permittedNumberOfCallsInHalfOpenState(3)
                .slowCallDurationThreshold(Duration.ofSeconds(10))
                .slowCallRateThreshold(80.0f)
                .automaticTransitionFromOpenToHalfOpenEnabled(true)
                .build();

        BulkheadConfig standardBulkhead = BulkheadConfig.custom()
                .maxConcurrentCalls(20)
                .maxWaitDuration(Duration.ofMillis(250))
                .build();

        BulkheadConfig aiBulkhead = BulkheadConfig.custom()
                .maxConcurrentCalls(8)
                .maxWaitDuration(Duration.ofMillis(500))
                .build();

        for (String name : EXTERNAL_BOUNDARIES) {
            circuitBreakerRegistry.circuitBreaker(name, externalDefaults);
            bulkheadRegistry.bulkhead(name, "ai".equals(name) ? aiBulkhead : standardBulkhead);
        }
        log.info("Initialized Resilience4j CircuitBreaker & Bulkhead boundaries: {}", EXTERNAL_BOUNDARIES);
    }
}
