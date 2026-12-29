package com.dawn.booking.service;

import com.dawn.booking.combo.repository.ComboOrderRepository;
import com.dawn.booking.repository.ReservationRepository;
import com.dawn.common.core.dto.event.UserAnonymizedEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserAnonymizedBookingListenerTest {

    @Mock
    ReservationRepository reservationRepository;

    @Mock
    ComboOrderRepository comboOrderRepository;

    @InjectMocks
    UserAnonymizedBookingListener listener;

    @Test
    void scrubsReservationAndComboOrderPiiForUser() {
        when(reservationRepository.anonymizeCustomerPiiByUserId(42L)).thenReturn(3);
        when(comboOrderRepository.anonymizeCustomerPiiByUserId(42L)).thenReturn(1);

        listener.onUserAnonymized(new UserAnonymizedEvent(42L));

        verify(reservationRepository).anonymizeCustomerPiiByUserId(42L);
        verify(comboOrderRepository).anonymizeCustomerPiiByUserId(42L);
    }
}
