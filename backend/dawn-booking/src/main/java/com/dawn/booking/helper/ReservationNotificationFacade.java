package com.dawn.booking.helper;

import com.dawn.booking.service.WaitlistService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class ReservationNotificationFacade {

    private final ReservationNotificationHelper notifications;
    private final WaitlistService waitlistService;

    public void requestRefund(String reservationCode) {
        notifications.requestRefund(reservationCode);
    }

    public void seatsChangedAfterCommit(Long showtimeId, Long userId, List<Long> seatIds, String eventType) {
        notifications.seatsChangedAfterCommit(showtimeId, userId, seatIds, eventType);
    }

    public void notifyWaitlistIfSeatsReleased(Long showtimeId, int releasedCount) {
        if (releasedCount > 0) {
            waitlistService.notifyWaitingForShowtime(showtimeId, releasedCount);
        }
    }
}
