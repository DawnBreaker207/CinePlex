package com.dawn.web.filter;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("DbGuardFilter single-flight readiness guard")
class DbGuardFilterTest {

    @Test
    @DisplayName("caches UP result within freshFor window")
    void cachesUpResult() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        DbGuardFilter filter = new DbGuardFilter(() -> {
            calls.incrementAndGet();
            return DbGuardFilter.ProbeStatus.UP;
        }, Duration.ofSeconds(10));

        MockHttpServletResponse res1 = new MockHttpServletResponse();
        MockHttpServletResponse res2 = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("GET", "/api/v1/movie"), res1, new MockFilterChain());
        filter.doFilter(new MockHttpServletRequest("GET", "/api/v1/movie"), res2, new MockFilterChain());

        assertThat(res1.getStatus()).isEqualTo(200);
        assertThat(res2.getStatus()).isEqualTo(200);
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("opens circuit immediately on DOWN and recovers on UP")
    void failsFastOnDownAndRecovers() throws Exception {
        AtomicReference<DbGuardFilter.ProbeStatus> state = new AtomicReference<>(DbGuardFilter.ProbeStatus.DOWN);
        DbGuardFilter filter = new DbGuardFilter(state::get, Duration.ZERO);

        MockHttpServletResponse downRes = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("GET", "/api/v1/movie"), downRes, new MockFilterChain());
        assertThat(downRes.getStatus()).isEqualTo(503);
        assertThat(downRes.getContentAsString()).contains("SERVICE_UNAVAILABLE");

        state.set(DbGuardFilter.ProbeStatus.UP);
        MockHttpServletResponse upRes = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("GET", "/api/v1/movie"), upRes, new MockFilterChain());
        assertThat(upRes.getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("requires 3 consecutive SLOW probes before failing fast")
    void slowThreshold() {
        DbGuardFilter filter = new DbGuardFilter(() -> DbGuardFilter.ProbeStatus.SLOW, Duration.ZERO);
        assertThat(filter.checkDown()).isFalse();
        assertThat(filter.checkDown()).isFalse();
        assertThat(filter.checkDown()).isTrue();
    }

    @Test
    @DisplayName("bypasses actuator, health and jwks paths")
    void bypassesHealthAndWellKnown() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        DbGuardFilter filter = new DbGuardFilter(() -> {
            calls.incrementAndGet();
            return DbGuardFilter.ProbeStatus.DOWN;
        }, Duration.ZERO);

        for (String path : new String[]{"/actuator/health", "/api/v1/actuator/info", "/health", "/.well-known/jwks.json"}) {
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(new MockHttpServletRequest("GET", path), res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }
        assertThat(calls.get()).isZero();
    }
}
