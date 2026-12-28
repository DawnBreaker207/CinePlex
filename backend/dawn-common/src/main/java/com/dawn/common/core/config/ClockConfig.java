package com.dawn.common.core.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * Single source of "now" for the whole app.
 * <p>
 * Showtimes are stored as cinema-local wall-clock time (show_date + show_time), so every
 * comparison against "now" must use the cinema's zone, not the JVM/container default
 * (a UTC container would otherwise shift check-in windows and "today" by 7 hours).
 * Inject this instead of calling {@code LocalDate.now()} / {@code LocalDateTime.now()};
 * tests can then pin time with {@link Clock#fixed}.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock(@Value("${app.timezone:Asia/Ho_Chi_Minh}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }
}
