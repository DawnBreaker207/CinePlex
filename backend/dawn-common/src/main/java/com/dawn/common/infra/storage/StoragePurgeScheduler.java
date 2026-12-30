package com.dawn.common.infra.storage;

import com.dawn.common.core.scheduling.DistributedSchedulerLock;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Periodically purges explicitly queued obsolete storage keys (never touches external https:// URLs).
 * Uses a shared Redis Set ({@value #PENDING_SET_KEY}) so keys queued on Node A are purged by whichever
 * replica acquires {@code storage-purge} lock. Falls back to local memory only if Redis is unavailable.
 */
@Component
@Slf4j
public class StoragePurgeScheduler {

    public static final String PENDING_SET_KEY = "cineplex:storage:purge:pending";

    private final FileStoragePort storagePort;
    private final DistributedSchedulerLock schedulerLock;
    private final StringRedisTemplate stringRedisTemplate;
    private final Set<String> localFallback = ConcurrentHashMap.newKeySet();

    @Autowired
    public StoragePurgeScheduler(
            FileStoragePort storagePort,
            DistributedSchedulerLock schedulerLock,
            @Autowired(required = false) StringRedisTemplate stringRedisTemplate) {
        this.storagePort = storagePort;
        this.schedulerLock = schedulerLock;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    public StoragePurgeScheduler(FileStoragePort storagePort, DistributedSchedulerLock schedulerLock) {
        this(storagePort, schedulerLock, null);
    }

    public void markForPurge(String keyOrUrl) {
        if (keyOrUrl == null || keyOrUrl.isBlank() || FileStoragePort.isExternalUrl(keyOrUrl)) {
            return;
        }
        if (stringRedisTemplate != null) {
            try {
                stringRedisTemplate.opsForSet().add(PENDING_SET_KEY, keyOrUrl);
                return;
            } catch (RuntimeException e) {
                log.warn("Redis unavailable while queuing purge key {}; using local fallback", keyOrUrl, e);
            }
        }
        localFallback.add(keyOrUrl);
    }

    @Scheduled(cron = "${app.storage.purge-cron:0 30 3 * * *}")
    public void purgePending() {
        if (!hasPendingKeys()) {
            return;
        }
        schedulerLock.executeIfAcquired("storage-purge", () -> {
            Set<String> snapshot = loadPendingKeys();
            int purged = 0;
            for (String key : snapshot) {
                try {
                    storagePort.delete(key);
                    removePendingKey(key);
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

    private boolean hasPendingKeys() {
        if (!localFallback.isEmpty()) {
            return true;
        }
        if (stringRedisTemplate == null) {
            return false;
        }
        try {
            Long size = stringRedisTemplate.opsForSet().size(PENDING_SET_KEY);
            return size != null && size > 0;
        } catch (RuntimeException e) {
            log.warn("Redis unavailable while checking pending purge queue", e);
            return false;
        }
    }

    private Set<String> loadPendingKeys() {
        Set<String> merged = new HashSet<>(localFallback);
        if (stringRedisTemplate != null) {
            try {
                Set<String> remote = stringRedisTemplate.opsForSet().members(PENDING_SET_KEY);
                if (remote != null) {
                    merged.addAll(remote);
                }
            } catch (RuntimeException e) {
                log.warn("Redis unavailable while loading pending purge queue", e);
            }
        }
        return merged;
    }

    private void removePendingKey(String key) {
        localFallback.remove(key);
        if (stringRedisTemplate != null) {
            try {
                stringRedisTemplate.opsForSet().remove(PENDING_SET_KEY, key);
            } catch (RuntimeException e) {
                log.warn("Redis unavailable while removing purged key {}", key, e);
            }
        }
    }
}
