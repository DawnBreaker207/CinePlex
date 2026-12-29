package com.dawn.web.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.sql.DataSource;
import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/**
 * Single-flight DB readiness guard inspired by D:\Code\Go\backend\internal\middleware\guard.go.
 * Caches DB probe results for 1s and ensures at most one thread probes the pool at a time,
 * preventing ping storms during transient saturation while failing fast (503) when the DB is down
 * or after 3 consecutive slow/timeout probes.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 5)
public class DbGuardFilter extends OncePerRequestFilter {

    static final Duration DEFAULT_FRESH_FOR = Duration.ofSeconds(1);
    static final int SLOW_PROBES_THRESHOLD = 3;

    private final ProbeResultSupplier probe;
    private final Duration freshFor;
    private final Clock clock;
    private final AtomicBoolean probing = new AtomicBoolean(false);

    private volatile Instant checkedAt;
    private volatile boolean isDown;
    private int slowCount;

    @FunctionalInterface
    interface ProbeResultSupplier {
        ProbeStatus check();
    }

    enum ProbeStatus {
        UP,
        SLOW,
        DOWN
    }

    @Autowired
    public DbGuardFilter(DataSource dataSource, Clock clock) {
        this(() -> probeDataSource(dataSource), DEFAULT_FRESH_FOR, clock);
    }

    DbGuardFilter(ProbeResultSupplier probe, Duration freshFor) {
        this(probe, freshFor, Clock.systemUTC());
    }

    DbGuardFilter(ProbeResultSupplier probe, Duration freshFor, Clock clock) {
        this.probe = probe;
        this.freshFor = freshFor;
        this.clock = clock;
    }

    private static ProbeStatus probeDataSource(DataSource dataSource) {
        try (Connection conn = dataSource.getConnection()) {
            return conn.isValid(1) ? ProbeStatus.UP : ProbeStatus.SLOW;
        } catch (SQLTimeoutException ex) {
            return ProbeStatus.SLOW;
        } catch (SQLException ex) {
            return ProbeStatus.DOWN;
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith("/actuator/")
                || path.startsWith("/api/v1/actuator/")
                || path.startsWith("/health")
                || path.startsWith("/.well-known/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        if (checkDown()) {
            response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(
                    "{\"code\":\"SERVICE_UNAVAILABLE\",\"message\":\"Database temporarily unavailable. Please try again.\"}"
            );
            return;
        }
        filterChain.doFilter(request, response);
    }

    boolean checkDown() {
        Instant now = Instant.now(clock);
        Instant last = checkedAt;
        if (last != null && Duration.between(last, now).compareTo(freshFor) < 0) {
            return isDown;
        }
        if (!probing.compareAndSet(false, true)) {
            return isDown;
        }
        try {
            ProbeStatus status = probe.check();
            synchronized (this) {
                checkedAt = Instant.now(clock);
                switch (status) {
                    case UP -> {
                        isDown = false;
                        slowCount = 0;
                    }
                    case SLOW -> {
                        slowCount++;
                        if (slowCount >= SLOW_PROBES_THRESHOLD) {
                            isDown = true;
                        }
                    }
                    case DOWN -> {
                        isDown = true;
                        slowCount = 0;
                    }
                }
                return isDown;
            }
        } finally {
            probing.set(false);
        }
    }

    static DbGuardFilter forTest(BooleanSupplier isUp, Duration freshFor) {
        return new DbGuardFilter(() -> isUp.getAsBoolean() ? ProbeStatus.UP : ProbeStatus.DOWN, freshFor);
    }
}
