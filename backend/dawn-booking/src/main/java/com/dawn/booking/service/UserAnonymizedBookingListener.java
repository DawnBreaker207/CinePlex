package com.dawn.booking.service;

import com.dawn.booking.combo.repository.ComboOrderRepository;
import com.dawn.booking.repository.ReservationRepository;
import com.dawn.common.core.dto.event.UserAnonymizedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Scrubs historical customer PII from booking records when a user exercises Decree 13/2023/ND-CP
 * account deletion, preserving financial/seat ledger integrity.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class UserAnonymizedBookingListener {

    private final ReservationRepository reservationRepository;
    private final ComboOrderRepository comboOrderRepository;

    @EventListener
    public void onUserAnonymized(UserAnonymizedEvent event) {
        int reservations = reservationRepository.anonymizeCustomerPiiByUserId(event.userId());
        int comboOrders = comboOrderRepository.anonymizeCustomerPiiByUserId(event.userId());
        log.info("Scrubbed customer PII for anonymized user {} (reservations={}, comboOrders={})",
                event.userId(), reservations, comboOrders);
    }
}
