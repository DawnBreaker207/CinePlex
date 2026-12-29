package com.dawn.web.coverage;

import com.dawn.booking.service.ReservationStateMachine;
import com.dawn.booking.service.ReservationStateMachine.Action;
import com.dawn.common.core.constant.ErrorCode;
import com.dawn.common.core.constant.ReservationStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Edge-case branch & condition coverage suite (ported from Auction ConditionCoverageComprehensiveTest).
 */
class ConditionCoverageComprehensiveTest {

    @Test
    @DisplayName("ReservationStateMachine allows initial transitions when DB row is null")
    void stateMachine_nullInitialState_allowsAllActions() {
        for (Action action : Action.values()) {
            assertThat(ReservationStateMachine.canTransition(null, action)).isTrue();
        }
    }

    @ParameterizedTest
    @EnumSource(value = ReservationStatus.class, names = {"CONFIRMED", "CANCELED", "FAILED", "EXPIRED", "REFUNDED"})
    @DisplayName("ReservationStateMachine blocks CONFIRM and release actions from terminal states")
    void stateMachine_terminalStates_blockConfirmAndRelease(ReservationStatus status) {
        assertThat(ReservationStateMachine.canTransition(status, Action.CONFIRM)).isFalse();
        assertThat(ReservationStateMachine.canTransition(status, Action.CANCEL)).isFalse();
        assertThat(ReservationStateMachine.canTransition(status, Action.FAIL)).isFalse();
        assertThat(ReservationStateMachine.canTransition(status, Action.EXPIRE)).isFalse();
        assertThat(ReservationStateMachine.canTransition(status, Action.FORCE_CANCEL)).isTrue();
    }

    @Test
    @DisplayName("ReservationStateMachine allows all valid transitions from PENDING")
    void stateMachine_pending_allowsEveryAction() {
        for (Action action : Action.values()) {
            assertThat(ReservationStateMachine.canTransition(ReservationStatus.PENDING, action)).isTrue();
        }
    }

    @Test
    @DisplayName("ErrorCode enum entries have unique names and non-blank formatted messages")
    void errorCodes_haveValidMessageTemplates() {
        Set<String> names = new HashSet<>();
        for (ErrorCode code : ErrorCode.values()) {
            assertThat(names.add(code.name())).isTrue();
            assertThat(code.format("a", "b")).isNotBlank();
        }
    }
}
