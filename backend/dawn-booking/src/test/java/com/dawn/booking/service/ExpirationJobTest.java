package com.dawn.booking.service;

import com.dawn.booking.model.Reservation;
import com.dawn.booking.repository.ReservationRepository;
import com.dawn.common.core.scheduling.DistributedSchedulerLock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("ExpirationJob")
class ExpirationJobTest {

    @Mock
    ReservationRepository reservationRepository;

    @Mock
    ReservationLifecycleService lifecycleService;

    @Mock
    DistributedSchedulerLock schedulerLock;

    @org.mockito.Spy
    Clock clock = Clock.fixed(Instant.parse("2026-12-28T08:00:00Z"), ZoneOffset.UTC);

    @InjectMocks
    ExpirationJob job;

    @BeforeEach
    void acquireLockInTests() {
        org.mockito.Mockito.when(schedulerLock.executeIfAcquired(any(), any()))
                .thenAnswer(invocation -> {
                    ((Runnable) invocation.getArgument(1)).run();
                    return true;
                });
    }

    @Test
    @DisplayName("expired PENDING reservation  release")
    void expirePending_shouldRelease() {
        Reservation reservation = ReservationTestData.buildReservation("CP-1", false);
        when(reservationRepository.findTop200ByIsDeletedFalseAndReservationStatusAndExpiredAtBeforeOrderByExpiredAtAsc(any(), any(Instant.class)))
                .thenReturn(List.of(reservation));

        job.expirePendingReservations();

        verify(lifecycleService).expire("CP-1");
    }

    @Test
    @DisplayName("concurrent transition (optimistic lock)  skip, keep scanning")
    void expirePending_optimisticLockOnOne_shouldSkipAndContinue() {
        Reservation r1 = ReservationTestData.buildReservation("CP-1", false);
        Reservation r2 = ReservationTestData.buildReservation("CP-2", false);
        when(reservationRepository.findTop200ByIsDeletedFalseAndReservationStatusAndExpiredAtBeforeOrderByExpiredAtAsc(any(), any(Instant.class)))
                .thenReturn(List.of(r1, r2));
        doThrow(new ObjectOptimisticLockingFailureException(Reservation.class.getName(), "CP-1"))
                .when(lifecycleService).expire("CP-1");

        assertThatCode(() -> job.expirePendingReservations()).doesNotThrowAnyException();

        verify(lifecycleService).expire("CP-2");
    }
}
