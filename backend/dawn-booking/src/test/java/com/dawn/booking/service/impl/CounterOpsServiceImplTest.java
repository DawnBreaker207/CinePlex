package com.dawn.booking.service.impl;

import com.dawn.booking.dto.response.BoxOfficeDayResponse;
import com.dawn.booking.dto.response.ReservationResponse;
import com.dawn.booking.helper.ReservationViewAssembler;
import com.dawn.booking.combo.model.ComboOrder;
import com.dawn.booking.model.Reservation;
import com.dawn.booking.model.ReservationChannel;
import com.dawn.booking.model.Ticket;
import com.dawn.booking.combo.repository.ComboOrderRepository;
import com.dawn.booking.repository.ReservationRepository;
import com.dawn.booking.repository.TicketRepository;
import com.dawn.common.core.constant.ReservationStatus;
import com.dawn.common.core.exception.ApiException;
import com.dawn.common.core.model.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CounterOpsServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-12-29T08:00:00Z");

    @Mock
    private ReservationRepository reservationRepository;
    @Mock
    private TicketRepository ticketRepository;
    @Mock
    private ComboOrderRepository comboOrderRepository;
    @Mock
    private ReservationViewAssembler assembler;

    private CounterOpsServiceImpl service;
    private AuthenticatedUser staff;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        service = new CounterOpsServiceImpl(reservationRepository, ticketRepository, comboOrderRepository, assembler, clock);
        staff = new AuthenticatedUser() {
            @Override
            public Long getId() {
                return 5L;
            }

            @Override
            public String getUsername() {
                return "staff01";
            }
        };
    }

    @Test
    void collectTickets_marksConfirmedReservationCollected() {
        Reservation confirmed = Reservation.builder()
                .id(1L).reservationCode("CP-1").reservationStatus(ReservationStatus.CONFIRMED)
                .collectedAt(NOW).collectedBy(5L).build();
        when(reservationRepository.markTicketsCollected("CP-1", ReservationStatus.CONFIRMED, NOW, 5L))
                .thenReturn(1);
        when(reservationRepository.findByReservationCode("CP-1")).thenReturn(Optional.of(confirmed));
        when(assembler.toResponse(confirmed)).thenReturn(ReservationResponse.builder()
                .reservationCode("CP-1").collectedAt(NOW).build());

        ReservationResponse res = service.collectTickets("cp-1", staff);

        assertThat(res.getCollectedAt()).isEqualTo(NOW);
        assertThat(confirmed.getCollectedBy()).isEqualTo(5L);
    }

    @Test
    void collectTickets_rejectsAlreadyCollected() {
        Reservation already = Reservation.builder()
                .id(2L).reservationCode("CP-2").reservationStatus(ReservationStatus.CONFIRMED).collectedAt(NOW).build();
        when(reservationRepository.markTicketsCollected("CP-2", ReservationStatus.CONFIRMED, NOW, 5L))
                .thenReturn(0);
        when(reservationRepository.findByReservationCode("CP-2")).thenReturn(Optional.of(already));

        assertThatThrownBy(() -> service.collectTickets("CP-2", staff))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void lookupByCode_supportsTicketIdPrefix() {
        Ticket ticket = Ticket.builder().id(77L).reservationId(9L).build();
        Reservation reservation = Reservation.builder().id(9L).reservationCode("CP-77").build();
        when(ticketRepository.findById(77L)).thenReturn(Optional.of(ticket));
        when(reservationRepository.findById(9L)).thenReturn(Optional.of(reservation));
        when(assembler.toResponse(reservation)).thenReturn(ReservationResponse.builder().reservationCode("CP-77").build());

        ReservationResponse res = service.lookupByCode("tk-77");

        assertThat(res.getReservationCode()).isEqualTo("CP-77");
    }

    @Test
    void getBoxOfficeDay_aggregatesCounterTicketsOnlineCollectedAndCombos() {
        Reservation counter = Reservation.builder()
                .id(1L).reservationCode("CT-1").channel(ReservationChannel.COUNTER)
                .reservationStatus(ReservationStatus.CONFIRMED).totalAmount(new BigDecimal("180000.00"))
                .createdAt(NOW).build();
        Reservation online = Reservation.builder()
                .id(2L).reservationCode("CP-2").channel(ReservationChannel.ONLINE)
                .reservationStatus(ReservationStatus.CONFIRMED).collectedAt(NOW).build();
        ComboOrder combo = ComboOrder.builder()
                .id(3L).orderCode("CB-1").soldChannel(ComboOrder.SoldChannel.COUNTER)
                .status(ComboOrder.Status.COLLECTED).totalAmount(new BigDecimal("79000.00"))
                .createdAt(NOW).build();

        when(reservationRepository.findByCreatedAtBetweenAndIsDeletedFalseOrderByCreatedAtDesc(any(), any()))
                .thenReturn(List.of(counter));
        when(reservationRepository.findByCollectedAtBetweenAndIsDeletedFalse(any(), any()))
                .thenReturn(List.of(online));
        when(comboOrderRepository.findByCreatedAtBetweenOrderByCreatedAtDesc(any(), any()))
                .thenReturn(List.of(combo));

        BoxOfficeDayResponse res = service.getBoxOfficeDay(LocalDate.of(2026, 12, 29));

        assertThat(res.counterTicketOrders()).isEqualTo(1);
        assertThat(res.counterTicketRevenue()).isEqualByComparingTo("180000.00");
        assertThat(res.onlineOrdersCollected()).isEqualTo(1);
        assertThat(res.counterComboOrders()).isEqualTo(1);
        assertThat(res.counterComboRevenue()).isEqualByComparingTo("79000.00");
        assertThat(res.totalCounterRevenue()).isEqualByComparingTo("259000.00");
        assertThat(res.recentEntries()).hasSize(2);
    }

    @Test
    void searchByPhone_rejectsShortPhoneAndReturnsRecentMatches() {
        assertThatThrownBy(() -> service.searchByPhone("123"))
                .isInstanceOf(ApiException.class);

        Reservation match = Reservation.builder().id(10L).reservationCode("CP-10").build();
        when(reservationRepository.findTop20ByCustomerPhoneAndCreatedAtAfterAndIsDeletedFalseOrderByCreatedAtDesc(
                any(), any())).thenReturn(List.of(match));
        when(assembler.toResponse(match)).thenReturn(ReservationResponse.builder().reservationCode("CP-10").build());

        List<ReservationResponse> list = service.searchByPhone("0912-345-678");
        assertThat(list).hasSize(1);
        assertThat(list.getFirst().getReservationCode()).isEqualTo("CP-10");
    }

    @Test
    void getShowtimeCancelImpact_countsConfirmedPendingAndTotalPaid() {
        Reservation r1 = Reservation.builder().reservationStatus(ReservationStatus.CONFIRMED).totalAmount(new BigDecimal("190000")).build();
        Reservation r2 = Reservation.builder().reservationStatus(ReservationStatus.CONFIRMED).totalAmount(new BigDecimal("95000")).build();
        Reservation r3 = Reservation.builder().reservationStatus(ReservationStatus.PENDING).totalAmount(new BigDecimal("95000")).build();
        when(reservationRepository.findByShowtimeIdAndReservationStatusIn(
                101L, List.of(ReservationStatus.CONFIRMED, ReservationStatus.PENDING)))
                .thenReturn(List.of(r1, r2, r3));

        var impact = service.getShowtimeCancelImpact(101L);

        assertThat(impact.confirmedOrders()).isEqualTo(2);
        assertThat(impact.pendingOrders()).isEqualTo(1);
        assertThat(impact.totalPaidAmount()).isEqualByComparingTo("285000");
    }
}
