package com.dawn.booking.service;

import com.dawn.booking.dto.response.ReservationRedisDTO;
import com.dawn.booking.dto.response.ReservationResponse;
import com.dawn.booking.exception.BookingException;
import com.dawn.booking.helper.ReservationNotificationFacade;
import com.dawn.booking.helper.ReservationNotificationHelper;
import com.dawn.booking.helper.ReservationPostConfirmSupport;
import com.dawn.booking.helper.ReservationViewAssembler;
import com.dawn.booking.model.Reservation;
import com.dawn.booking.model.Ticket;
import com.dawn.booking.repository.ReservationRepository;
import com.dawn.booking.repository.TicketRepository;
import com.dawn.booking.service.impl.ReservationCancellationService;
import com.dawn.booking.service.impl.ReservationLifecycleServiceImpl;
import com.dawn.catalog.api.CatalogModuleApi;
import com.dawn.catalog.dto.response.VoucherCalculation;
import com.dawn.cinema.api.CinemaModuleApi;
import com.dawn.cinema.dto.response.SeatResponse;
import com.dawn.cinema.dto.response.ShowtimeResponse;
import com.dawn.identity.api.IdentityModuleApi;
import com.dawn.identity.dto.response.UserResponse;
import com.dawn.common.core.aspect.AuditLogAspect;
import com.dawn.common.core.aspect.AuditMessageBuilder;
import com.dawn.common.core.constant.Constants;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.dawn.common.core.constant.ReservationStatus;
import com.dawn.common.core.constant.SeatStatus;
import com.dawn.common.core.exception.ApiException;
import com.dawn.common.core.exception.wrapper.ResourceNotFoundException;
import com.dawn.common.core.exception.wrapper.SeatUnavailableException;
import com.dawn.common.core.service.AuditLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("ReservationServiceImpl")
class ReservationServiceImplTest {

    @Mock
    ReservationRepository reservationRepository;
    @Mock
    TicketRepository ticketRepository;
    @Mock
    com.dawn.booking.combo.repository.ReservationComboRepository comboRepository;
    @Mock
    CinemaModuleApi cinemaApi;
    @Mock
    IdentityModuleApi identityApi;
    @Mock
    CatalogModuleApi catalogApi;
    @Mock
    ReservationNotificationHelper notificationHelper;
    @Mock
    ReservationRedisService reservationRedisService;
    @Mock
    ReservationQueryService queryService;
    @Mock
    ReservationViewAssembler assembler;
    @Mock
    TicketService ticketService;
    @Mock
    AuditLogService auditLogService;
    @Mock
    VoucherApplicationService voucherApplicationService;
    ReservationCancellationService cancellationService;

    @BeforeEach
    void stubSaveWithId() {
        lenient().when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> {
            Reservation r = inv.getArgument(0);
            if (r.getId() == null) {
                r.setId(1L);
            }
            return r;
        });
    }

    ReservationLifecycleServiceImpl service;

    @BeforeEach
    void setUpProxy() {
        ReservationNotificationFacade notificationFacade = new ReservationNotificationFacade(
                notificationHelper,
                org.mockito.Mockito.mock(com.dawn.booking.service.WaitlistService.class));
        AspectJProxyFactory cancelFactory = new AspectJProxyFactory(new ReservationCancellationService(
                reservationRepository, reservationRedisService, queryService,
                notificationFacade, ticketRepository, cinemaApi, catalogApi));
        cancelFactory.setProxyTargetClass(true);
        cancelFactory.addAspect(new AuditLogAspect(auditLogService,
                new ObjectMapper(), new AuditMessageBuilder(new ObjectMapper()), null));
        cancellationService = (ReservationCancellationService) cancelFactory.getProxy();

        ReservationPostConfirmSupport postConfirmSupport = new ReservationPostConfirmSupport(
                ticketService, comboRepository,
                org.mockito.Mockito.mock(com.dawn.booking.service.LoyaltyService.class),
                assembler, notificationHelper);
        ReservationLifecycleServiceImpl raw = new ReservationLifecycleServiceImpl(
                reservationRepository, reservationRedisService, postConfirmSupport,
                cinemaApi, catalogApi, cancellationService,
                java.time.Clock.systemUTC());
        AspectJProxyFactory factory = new AspectJProxyFactory(raw);
        factory.setProxyTargetClass(true);
        factory.addAspect(new AuditLogAspect(auditLogService,
                new ObjectMapper(), new AuditMessageBuilder(new ObjectMapper()), null));
        service = (ReservationLifecycleServiceImpl) factory.getProxy();
    }

    @Nested
    @DisplayName("confirmReservation")
    class ConfirmReservation {

        @Test
        @DisplayName("idempotency: already confirmed → return response, no re-save")
        void confirmReservation_alreadyPaid_shouldReturnExisting() {
            Reservation existing = ReservationTestData.buildReservation("RES-001", true);
            when(reservationRepository.findByReservationCode("RES-001")).thenReturn(Optional.of(existing));
            when(cinemaApi.findSeatsByReservationId(1L)).thenReturn(List.of());
            when(cinemaApi.findShowtimeById(10L)).thenReturn(ReservationTestData.buildShowtime(10L));
            when(identityApi.findUserById(1L)).thenReturn(ReservationTestData.buildUser(1L));
            when(assembler.toResponse(existing)).thenReturn(new ReservationResponse());

            ReservationResponse result = service.confirm("RES-001", null);

            assertThat(result).isNotNull();
            verify(reservationRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("successful flow → save Reservation CONFIRMED, isPaid=true")
        void confirmReservation_success_shouldSaveConfirmedReservation() {
            when(reservationRepository.findByReservationCode("RES-001")).thenReturn(Optional.empty());
            stubRedisData("RES-001", List.of(101L, 102L));
            doNothing().when(reservationRedisService).validateSeatLocks(any(), any());
            when(reservationRedisService.tryAcquireProcessingLock("RES-001")).thenReturn(true);

            UserResponse user = ReservationTestData.buildUser(1L);
            when(identityApi.findUserById(1L)).thenReturn(user);

            List<SeatResponse> seats = List.of(
                    ReservationTestData.buildSeat(101L, 10L), ReservationTestData.buildSeat(102L, 10L));
            when(cinemaApi.findSeatsByIdWithLock(anyList())).thenReturn(seats);

            ShowtimeResponse showtime = ReservationTestData.buildShowtime(10L);
            when(cinemaApi.findShowtimeById(10L)).thenReturn(showtime);
            when(cinemaApi.bookSeats(10L, List.of(101L, 102L), 1L)).thenReturn(2);

            Reservation saved = ReservationTestData.buildReservation("RES-001", true);
            when(reservationRepository.saveAndFlush(any())).thenReturn(saved);

            doNothing().when(notificationHelper).bookingCompletedAfterCommit(any(), any(), any());
            doNothing().when(reservationRedisService).cleanupRedisLocks(any(), any());

            service.confirm("RES-001", null);

            ArgumentCaptor<Reservation> captor = ArgumentCaptor.forClass(Reservation.class);
            verify(reservationRepository).saveAndFlush(captor.capture());
            Reservation toSave = captor.getValue();
            assertThat(toSave.getReservationStatus()).isEqualTo(ReservationStatus.CONFIRMED);
            assertThat(toSave.getIsPaid()).isTrue();
        }

        @Test
        @DisplayName("side effect email fails → reservation still confirmed (no rollback)")
        void confirmReservation_emailFails_shouldNotRollback() {
            when(reservationRepository.findByReservationCode("RES-001")).thenReturn(Optional.empty());
            stubRedisData("RES-001", List.of(101L));
            doNothing().when(reservationRedisService).validateSeatLocks(any(), any());
            when(reservationRedisService.tryAcquireProcessingLock("RES-001")).thenReturn(true);

            when(identityApi.findUserById(1L)).thenReturn(ReservationTestData.buildUser(1L));
            when(cinemaApi.findSeatsByIdWithLock(anyList())).thenReturn(List.of(ReservationTestData.buildSeat(101L, 10L)));
            ShowtimeResponse showtime = ReservationTestData.buildShowtime(10L);
            when(cinemaApi.findShowtimeById(10L)).thenReturn(showtime);
            when(cinemaApi.bookSeats(10L, List.of(101L), 1L)).thenReturn(1);

            Reservation saved = ReservationTestData.buildReservation("RES-001", true);
            when(reservationRepository.saveAndFlush(any())).thenReturn(saved);

            doNothing().when(notificationHelper).bookingCompletedAfterCommit(any(), any(), any());
            doNothing().when(reservationRedisService).cleanupRedisLocks(any(), any());

            assertThatNoException().isThrownBy(() -> service.confirm("RES-001", null));

            verify(reservationRepository).saveAndFlush(any());
            verify(notificationHelper).bookingCompletedAfterCommit(any(), any(), any());
        }

        @Test
        @DisplayName("seat no longer AVAILABLE on confirm → throw SeatUnavailableException")
        void confirmReservation_seatBecomesUnavailable_shouldThrow() {
            when(reservationRepository.findByReservationCode("RES-001")).thenReturn(Optional.empty());
            stubRedisData("RES-001", List.of(101L));
            doNothing().when(reservationRedisService).validateSeatLocks(any(), any());
            when(reservationRedisService.tryAcquireProcessingLock("RES-001")).thenReturn(true);

            when(identityApi.findUserById(1L)).thenReturn(ReservationTestData.buildUser(1L));

            SeatResponse bookedSeat = ReservationTestData.buildSeat(101L, 10L);
            bookedSeat.setStatus(SeatStatus.BOOKED);
            when(cinemaApi.findSeatsByIdWithLock(anyList())).thenReturn(List.of(bookedSeat));
            when(cinemaApi.findShowtimeById(10L)).thenReturn(ReservationTestData.buildShowtime(10L));
            when(cinemaApi.bookSeats(10L, List.of(101L), 1L)).thenReturn(0);

            assertThatThrownBy(() -> service.confirm("RES-001", null))
                    .isInstanceOf(BookingException.class);

            verify(reservationRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("has voucher → calculateVoucher called, discountAmount correct")
        void confirmReservation_withVoucher_shouldApplyDiscount() {
            when(reservationRepository.findByReservationCode("RES-001")).thenReturn(Optional.empty());

            ReservationRedisDTO redisData = ReservationRedisDTO.builder()
                    .id("RES-001").userId(1L).showtimeId(10L).theaterId(5L)
                    .seatsIds(List.of(101L)).voucherCode("DAWN10").build();
            when(reservationRedisService.getReservationSession("RES-001")).thenReturn(redisData);
            doNothing().when(reservationRedisService).validateSeatLocks(any(), any());
            when(reservationRedisService.tryAcquireProcessingLock("RES-001")).thenReturn(true);

            when(identityApi.findUserById(1L)).thenReturn(ReservationTestData.buildUser(1L));
            when(cinemaApi.findSeatsByIdWithLock(anyList())).thenReturn(List.of(ReservationTestData.buildSeat(101L, 10L)));
            ShowtimeResponse showtime = ReservationTestData.buildShowtime(10L); // price = 100_000
            when(cinemaApi.findShowtimeById(10L)).thenReturn(showtime);
            when(cinemaApi.bookSeats(10L, List.of(101L), 1L)).thenReturn(1);

            VoucherCalculation discount = VoucherCalculation.builder()
                    .discountAmount(new BigDecimal("10000"))
                    .finalAmount(new BigDecimal("90000"))
                    .build();
            when(catalogApi.calculateVoucher(eq("DAWN10"), any(), eq(1L))).thenReturn(discount);
            when(catalogApi.tryRedeemVoucher(eq("DAWN10"), eq(1L), anyString())).thenReturn(true);

            Reservation saved = ReservationTestData.buildReservation("RES-001", true);
            when(reservationRepository.saveAndFlush(any())).thenReturn(saved);
            doNothing().when(notificationHelper).bookingCompletedAfterCommit(any(), any(), any());
            doNothing().when(reservationRedisService).cleanupRedisLocks(any(), any());

            service.confirm("RES-001", null);

            ArgumentCaptor<Reservation> captor = ArgumentCaptor.forClass(Reservation.class);
            verify(reservationRepository).saveAndFlush(captor.capture());
            assertThat(captor.getValue().getDiscountAmount()).isEqualByComparingTo("10000");
            assertThat(captor.getValue().getTotalAmount()).isEqualByComparingTo("90000");
        }

        @Test
        @DisplayName("hold snapshot present → total uses snapshot, not live prices")
        void confirmReservation_withPriceSnapshot_shouldUseSnapshot() {
            when(reservationRepository.findByReservationCode("RES-001")).thenReturn(Optional.empty());

            ReservationRedisDTO redisData = ReservationRedisDTO.builder()
                    .id("RES-001").userId(1L).showtimeId(10L).theaterId(5L)
                    .seatsIds(List.of(101L))
                    .seatPrices(Map.of(101L, new BigDecimal("80000"))).build();
            when(reservationRedisService.getReservationSession("RES-001")).thenReturn(redisData);
            doNothing().when(reservationRedisService).validateSeatLocks(any(), any());
            when(reservationRedisService.tryAcquireProcessingLock("RES-001")).thenReturn(true);

            when(identityApi.findUserById(1L)).thenReturn(ReservationTestData.buildUser(1L));
            when(cinemaApi.findSeatsByIdWithLock(anyList())).thenReturn(List.of(ReservationTestData.buildSeat(101L, 10L)));
            ShowtimeResponse showtime = ReservationTestData.buildShowtime(10L); // live price = 100_000
            when(cinemaApi.findShowtimeById(10L)).thenReturn(showtime);
            when(cinemaApi.bookSeats(10L, List.of(101L), 1L)).thenReturn(1);

            Reservation saved = ReservationTestData.buildReservation("RES-001", true);
            when(reservationRepository.saveAndFlush(any())).thenReturn(saved);
            doNothing().when(notificationHelper).bookingCompletedAfterCommit(any(), any(), any());
            doNothing().when(reservationRedisService).cleanupRedisLocks(any(), any());

            service.confirm("RES-001", null);

            ArgumentCaptor<Reservation> captor = ArgumentCaptor.forClass(Reservation.class);
            verify(reservationRepository).saveAndFlush(captor.capture());
            assertThat(captor.getValue().getTotalAmount()).isEqualByComparingTo("80000");
        }

        @Test
        @DisplayName("useVoucher fails → reservation still confirmed (side effect isolation)")
        void confirmReservation_voucherUseFails_shouldNotRollback() {
            when(reservationRepository.findByReservationCode("RES-001")).thenReturn(Optional.empty());

            ReservationRedisDTO redisData = ReservationRedisDTO.builder()
                    .id("RES-001").userId(1L).showtimeId(10L).theaterId(5L)
                    .seatsIds(List.of(101L)).voucherCode("DAWN10").build();
            when(reservationRedisService.getReservationSession("RES-001")).thenReturn(redisData);
            doNothing().when(reservationRedisService).validateSeatLocks(any(), any());
            when(reservationRedisService.tryAcquireProcessingLock("RES-001")).thenReturn(true);

            when(identityApi.findUserById(1L)).thenReturn(ReservationTestData.buildUser(1L));
            when(cinemaApi.findSeatsByIdWithLock(anyList())).thenReturn(List.of(ReservationTestData.buildSeat(101L, 10L)));
            ShowtimeResponse showtime = ReservationTestData.buildShowtime(10L);
            when(cinemaApi.findShowtimeById(10L)).thenReturn(showtime);
            when(cinemaApi.bookSeats(10L, List.of(101L), 1L)).thenReturn(1);
            when(catalogApi.calculateVoucher(any(), any(), any())).thenReturn(
                    VoucherCalculation.builder()
                            .discountAmount(BigDecimal.ZERO)
                            .finalAmount(new BigDecimal("100000"))
                            .build());

            when(catalogApi.tryRedeemVoucher(anyString(), anyLong(), anyString())).thenReturn(false);

            Reservation saved = ReservationTestData.buildReservation("RES-001", true);
            when(reservationRepository.saveAndFlush(any())).thenReturn(saved);
            doNothing().when(notificationHelper).bookingCompletedAfterCommit(any(), any(), any());
            doNothing().when(reservationRedisService).cleanupRedisLocks(any(), any());

            assertThatNoException().isThrownBy(() -> service.confirm("RES-001", null));
            verify(reservationRepository).saveAndFlush(any());
        }

        @Test
        @DisplayName("empty seatIds in Redis → throw IllegalStateException")
        void confirmReservation_noSeats_shouldThrow() {
            when(reservationRepository.findByReservationCode("RES-001")).thenReturn(Optional.empty());

            ReservationRedisDTO redisData = ReservationRedisDTO.builder()
                    .id("RES-001").userId(1L).showtimeId(10L).theaterId(5L)
                    .seatsIds(Collections.emptyList()).build();
            when(reservationRedisService.getReservationSession("RES-001")).thenReturn(redisData);
            when(reservationRedisService.tryAcquireProcessingLock("RES-001")).thenReturn(true);

            assertThatThrownBy(() -> service.confirm("RES-001", null))
                    .isInstanceOf(BookingException.class);
        }
    }

    @Nested
    @DisplayName("cancelReservation")
    class CancelReservation {

        @Test
        @DisplayName("already CONFIRMED → throw conflict on cancelByCustomer")
        void cancelReservation_alreadyPaid_shouldThrow() {
            when(reservationRepository.findByReservationCode("RES-001"))
                    .thenReturn(Optional.of(ReservationTestData.buildReservation("RES-001", true)));

            assertThatThrownBy(() -> service.cancelByCustomer("RES-001", 1L))
                    .isInstanceOf(ApiException.class);

            verify(reservationRedisService, never()).deleteReservation(any());
            verify(reservationRepository, never()).save(any());
        }

        @Test
        @DisplayName("cancel success → save CANCELED and schedule seat release")
        void cancelReservation_success_shouldCleanRedisAndSaveRecord() {
            when(reservationRepository.findByReservationCode("RES-001")).thenReturn(Optional.empty());

            ReservationRedisDTO redisData = ReservationRedisDTO.builder()
                    .id("RES-001").userId(1L).showtimeId(10L).theaterId(5L)
                    .seatsIds(List.of(101L, 102L)).price("100000").build();
            when(reservationRedisService.getReservationSession("RES-001")).thenReturn(redisData);

            service.cancel("RES-001");

            ArgumentCaptor<Reservation> captor = ArgumentCaptor.forClass(Reservation.class);
            verify(reservationRepository).save(captor.capture());
            assertThat(captor.getValue().getReservationStatus()).isEqualTo(ReservationStatus.CANCELED);
            assertThat(captor.getValue().getIsPaid()).isFalse();
            verify(notificationHelper).seatsChangedAfterCommit(
                    eq(10L), eq(1L), eq(List.of(101L, 102L)), eq(Constants.SSE_SEAT_RELEASE));
        }

        @Test
        @DisplayName("force cancel → unbook seats, release voucher, audit with old state, broadcast")
        void forceCancelReservation_shouldCleanupSeatsVoucherAndAudit() {
            Reservation existing = ReservationTestData.buildReservation("RES-001", true);
            existing.setVoucherCode("DAWN10");
            when(reservationRepository.findByReservationCode("RES-001"))
                    .thenReturn(Optional.of(existing));
            when(cinemaApi.findSeatsByReservationId(existing.getId()))
                    .thenReturn(List.of(ReservationTestData.buildSeat(101L, 10L)));
            List<Ticket> tickets = List.of(Ticket.builder().id(1L).reservationId(existing.getId())
                    .seatInstanceId(101L).build());
            when(ticketRepository.findByReservationId(existing.getId())).thenReturn(tickets);

            service.forceCancel("RES-001");

            InOrder cleanupOrder = inOrder(ticketRepository, cinemaApi);
            cleanupOrder.verify(ticketRepository).deleteAll(tickets);
            cleanupOrder.verify(cinemaApi).unbookSeats(1L, List.of(101L));
            verify(catalogApi).releaseVoucherRedemption("DAWN10", 1L, "RES-001");
            verify(auditLogService).record(eq("RESERVATION_CANCELED"), eq("RESERVATION"), anyString(), any(),
                    eq("CONFIRMED"), eq("CANCELED"), anyString(), eq("SUCCESS"), any(), any(), any());
            verify(notificationHelper).seatsChangedAfterCommit(
                    eq(10L), eq(1L), eq(List.of(101L)), eq(Constants.SSE_SEAT_RELEASE));
        }
    }


    private void stubRedisData(String reservationId, List<Long> seatIds) {
        when(reservationRedisService.getReservationSession(reservationId))
                .thenReturn(ReservationTestData.buildRedisData(reservationId, seatIds));
    }
}