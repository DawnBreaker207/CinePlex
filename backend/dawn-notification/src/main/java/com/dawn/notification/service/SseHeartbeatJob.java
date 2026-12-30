package com.dawn.notification.service;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodically emits SSE heartbeat frames so client ZombieSocketWatchdog
 * stays calm on quiet showtime channels and dead sockets are pruned promptly.
 */
@Component
@RequiredArgsConstructor
public class SseHeartbeatJob {

    private final SseConnectionRegistry registry;

    @Scheduled(fixedRateString = "${app.sse.heartbeat-ms:20000}")
    public void sendHeartbeats() {
        registry.broadcastHeartbeat();
    }
}
