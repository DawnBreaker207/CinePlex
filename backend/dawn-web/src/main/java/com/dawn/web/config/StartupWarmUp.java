package com.dawn.web.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataAccessException;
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
                log.info("Startup warm-up completed");
                return;
            } catch (DataAccessException e) {
                if (i == 9) {
                    log.warn("JDBC warm-up did not succeed after {} attempts", i + 1, e);
                } else {
                    log.debug("JDBC warm-up attempt {} failed", i + 1, e);
                }
            }
        }
    }
}
