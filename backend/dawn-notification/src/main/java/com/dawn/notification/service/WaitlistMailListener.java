package com.dawn.notification.service;

import com.dawn.common.core.constant.RabbitMQConstants;
import com.dawn.common.core.dto.event.WaitlistSeatAvailableEvent;
import com.dawn.common.core.event.ProcessedEvent;
import com.dawn.common.core.event.ProcessedEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Slf4j
@RequiredArgsConstructor
public class WaitlistMailListener {

    private final EmailService emailService;
    private final ProcessedEventRepository dedupRepository;

    @RabbitListener(queues = RabbitMQConstants.QUEUE_NOTIFICATION_WAITLIST_AVAILABLE,
            containerFactory = "notificationListenerContainerFactory")
    @Transactional
    public void handleWaitlistAvailable(WaitlistSeatAvailableEvent event) {
        String eventId = "waitlist-available:" + event.waitlistId();
        if (dedupRepository.existsById(eventId)) {
            log.info("Skipping duplicate waitlist mail for entry {}", event.waitlistId());
            return;
        }
        try {
            emailService.sendWaitlistSeatAvailableEmail(
                    event.to(), event.movieTitle(), event.showtimeInfo(), event.seatsFreed());
            dedupRepository.save(ProcessedEvent.builder().eventId(eventId).build());
            log.info("[Notification] Waitlist seat-available email sent for entry {}", event.waitlistId());
        } catch (DataIntegrityViolationException e) {
            log.info("Waitlist mail {} already processed concurrently, skipping", eventId);
        } catch (RuntimeException e) {
            log.error("[Notification] Failed to send waitlist email for entry {}: {}",
                    event.waitlistId(), e.getMessage(), e);
            throw e;
        }
    }
}
