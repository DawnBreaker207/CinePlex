package com.dawn.common.core.outbox;

import com.dawn.common.core.scheduling.DistributedSchedulerLock;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class OutboxPublisher {

    private final DistributedSchedulerLock schedulerLock;
    private final OutboxBatchProcessor outboxBatchProcessor;

    @Scheduled(fixedDelayString = "${app.outbox.publish-interval-ms:5000}")
    public void publishPending() {
        schedulerLock.executeIfAcquired("cineplex:outbox-publisher", outboxBatchProcessor::publishClaimedBatch);
    }
}