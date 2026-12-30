package com.dawn.notification.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ShowtimeSseTokenStore TTL & showtime binding")
class ShowtimeSseTokenStoreTest {

    static class MutableClock extends Clock {
        private Instant current = Instant.parse("2026-12-29T08:00:00Z");

        void advance(Duration d) {
            current = current.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }

    @Test
    @DisplayName("issues reusable token bound strictly to one showtime until expiry")
    void issueValidateAndExpire() {
        MutableClock clock = new MutableClock();
        ShowtimeSseTokenStore store = new ShowtimeSseTokenStore(clock, Duration.ofSeconds(30));

        String token = store.issue(101L, 7L);
        assertThat(token).hasSize(48);
        assertThat(store.validate(token, 101L)).isTrue();
        assertThat(store.validate(token, 101L)).isTrue(); // reusable for reconnect
        assertThat(store.validate(token, 202L)).isFalse(); // wrong showtime

        clock.advance(Duration.ofSeconds(31));
        assertThat(store.validate(token, 101L)).isFalse();
        assertThat(store.size()).isZero();
    }

    @Test
    @DisplayName("rejects blank or unknown tokens")
    void rejectsInvalid() {
        ShowtimeSseTokenStore store = new ShowtimeSseTokenStore(new MutableClock());
        assertThat(store.validate("", 1L)).isFalse();
        assertThat(store.validate(null, 1L)).isFalse();
        assertThat(store.validate("unknown", 1L)).isFalse();
    }
}
