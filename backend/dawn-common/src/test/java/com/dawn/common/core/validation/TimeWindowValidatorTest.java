package com.dawn.common.core.validation;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("TimeWindowValidator")
class TimeWindowValidatorTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @ValidTimeWindow
    record ShowtimeRange(LocalDateTime startTime, LocalDateTime endTime) {}

    @ValidTimeWindow(startField = "from", endField = "to", allowEqual = true)
    record VoucherRange(LocalDateTime from, LocalDateTime to) {}

    @Test
    void validRange_passes() {
        var now = LocalDateTime.of(2026, 12, 28, 10, 0);
        assertThat(validator.validate(new ShowtimeRange(now, now.plusHours(2)))).isEmpty();
    }

    @Test
    void endBeforeStart_fails() {
        var now = LocalDateTime.of(2026, 12, 28, 10, 0);
        assertThat(validator.validate(new ShowtimeRange(now.plusHours(2), now))).hasSize(1);
    }

    @Test
    void equalWhenNotAllowed_fails() {
        var now = LocalDateTime.of(2026, 12, 28, 10, 0);
        assertThat(validator.validate(new ShowtimeRange(now, now))).hasSize(1);
    }

    @Test
    void equalWhenAllowed_passes() {
        var now = LocalDateTime.of(2026, 12, 28, 10, 0);
        assertThat(validator.validate(new VoucherRange(now, now))).isEmpty();
    }

    @Test
    void nullBoundary_ignored() {
        var now = LocalDateTime.of(2026, 12, 28, 10, 0);
        assertThat(validator.validate(new ShowtimeRange(now, null))).isEmpty();
    }
}
