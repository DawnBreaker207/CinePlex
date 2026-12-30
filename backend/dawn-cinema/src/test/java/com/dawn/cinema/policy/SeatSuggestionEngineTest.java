package com.dawn.cinema.policy;

import com.dawn.cinema.dto.response.SeatResponse;
import com.dawn.common.core.constant.SeatStatus;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SeatSuggestionEngineTest {

    private SeatResponse seat(long id, String label, SeatStatus status) {
        return SeatResponse.builder()
                .id(id)
                .seatNumber(label)
                .seatType("NORMAL")
                .status(status)
                .build();
    }

    @Test
    void prefersContiguousCenterSeatsWithoutOrphanGap() {
        List<SeatResponse> seats = List.of(
                seat(1, "A1", SeatStatus.AVAILABLE),
                seat(2, "A2", SeatStatus.AVAILABLE),
                seat(3, "A3", SeatStatus.AVAILABLE),
                seat(4, "A4", SeatStatus.BOOKED),
                seat(5, "A5", SeatStatus.AVAILABLE),
                seat(6, "A6", SeatStatus.AVAILABLE)
        );
        var suggestions = SeatSuggestionEngine.suggest(seats, 2, 3);
        assertThat(suggestions).isNotEmpty();
        assertThat(suggestions.getFirst().seatNumbers()).containsExactly("A5", "A6");
        assertThat(suggestions.getFirst().leavesOrphanSeat()).isFalse();
    }

    @Test
    void flagsOrphanSeatWhenNoCleanAlternativeExists() {
        List<SeatResponse> seats = List.of(
                seat(1, "B1", SeatStatus.AVAILABLE),
                seat(2, "B2", SeatStatus.AVAILABLE),
                seat(3, "B3", SeatStatus.AVAILABLE),
                seat(4, "B4", SeatStatus.BOOKED)
        );
        var suggestions = SeatSuggestionEngine.suggest(seats, 2, 2);
        assertThat(suggestions).hasSize(2);
        assertThat(suggestions.getFirst().leavesOrphanSeat()).isTrue();
    }

    @Test
    void returnsEmptyWhenNoContiguousSeatsAvailable() {
        List<SeatResponse> seats = List.of(
                seat(1, "C1", SeatStatus.AVAILABLE),
                seat(2, "C2", SeatStatus.BOOKED),
                seat(3, "C3", SeatStatus.AVAILABLE)
        );
        assertThat(SeatSuggestionEngine.suggest(seats, 2, 3)).isEmpty();
    }
}
