package com.dawn.common.core.utils;

import com.dawn.common.core.constant.ReservationStatus;
import com.dawn.common.core.exception.ApiException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StateMachineValidatorTest {

    @Test
    void validate_allowsConfiguredAndRejectsInvalidTransitions() {
        StateMachineValidator validator = new StateMachineValidator();
        validator.allowAll("reservation", ReservationStatus.class,
                ReservationStatus.PENDING, ReservationStatus.CONFIRMED, ReservationStatus.CANCELED);

        assertThat(validator.validate("reservation", ReservationStatus.PENDING, ReservationStatus.CONFIRMED))
                .isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(validator.canTransition("reservation", ReservationStatus.CANCELED, ReservationStatus.CONFIRMED))
                .isFalse();
        assertThatThrownBy(() -> validator.validate("reservation", ReservationStatus.CANCELED, ReservationStatus.CONFIRMED))
                .isInstanceOf(ApiException.class);
    }
}
