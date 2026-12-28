package com.dawn.web.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * Primes HikariCP connections and JDBC path asynchronously after startup.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class StartupWarmUp {

    private final JdbcTemplate jdbcTemplate;

    @Async
    @EventListener(ApplicationReadyEvent.class)
    public void warmUp() {
        log.info("Startup warm-up: priming JDBC connection pool");
        for (int i = 0; i < 10; i++) {
            try {
                jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            } catch (Exception e) {
                log.debug("Warm-up iteration {} failed: {}", i, e.getMessage());
            }
        }
        log.info("Startup warm-up completed");
    }
}
