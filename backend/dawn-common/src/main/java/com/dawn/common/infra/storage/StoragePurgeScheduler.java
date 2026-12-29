package com.dawn.common.infra.storage;

import com.dawn.common.core.scheduling.DistributedSchedulerLock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Periodically purges explicitly queued obsolete storage keys (never touches external https:// URLs).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class StoragePurgeScheduler {

    private final FileStoragePort storagePort;
    private final DistributedSchedulerLock schedulerLock;
    private final Set<String> pendingKeys = ConcurrentHashMap.newKeySet();

    public void markForPurge(String keyOrUrl) {
        if (keyOrUrl == null || keyOrUrl.isBlank() || FileStoragePort.isExternalUrl(keyOrUrl)) {
            return;
        }
        pendingKeys.add(keyOrUrl);
    }

    @Scheduled(cron = "${app.storage.purge-cron:0 30 3 * * *}")
    public void purgePending() {
        if (pendingKeys.isEmpty()) {
            return;
        }
        schedulerLock.executeIfAcquired("storage-purge", () -> {
            var snapshot = Set.copyOf(pendingKeys);
            int purged = 0;
            for (String key : snapshot) {
                try {
                    storagePort.delete(key);
                    pendingKeys.remove(key);
                    purged++;
                } catch (RuntimeException e) {
                    log.warn("Failed to purge storage key {}; will retry next cycle", key, e);
                }
            }
            if (purged > 0) {
                log.info("Purged {} obsolete storage object(s)", purged);
            }
        });
    }
}
