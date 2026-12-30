package com.dawn.common.infra.storage;

import com.dawn.common.core.scheduling.DistributedSchedulerLock;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class StoragePurgeSchedulerTest {

    @Test
    void nodeBSeesAndPurgesKeysQueuedByNodeAViaSharedRedisSet() {
        Set<String> sharedRedisSet = new HashSet<>();
        @SuppressWarnings("unchecked")
        SetOperations<String, String> setOps = mock(SetOperations.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.opsForSet()).thenReturn(setOps);
        when(setOps.add(eq(StoragePurgeScheduler.PENDING_SET_KEY), anyString())).thenAnswer(inv -> {
            sharedRedisSet.add(inv.getArgument(1));
            return 1L;
        });
        when(setOps.size(StoragePurgeScheduler.PENDING_SET_KEY)).thenAnswer(inv -> (long) sharedRedisSet.size());
        when(setOps.members(StoragePurgeScheduler.PENDING_SET_KEY)).thenAnswer(inv -> Set.copyOf(sharedRedisSet));
        when(setOps.remove(eq(StoragePurgeScheduler.PENDING_SET_KEY), any())).thenAnswer(inv -> {
            sharedRedisSet.remove(inv.getArgument(1));
            return 1L;
        });

        FileStoragePort storagePort = mock(FileStoragePort.class);
        DistributedSchedulerLock lock = mock(DistributedSchedulerLock.class);
        when(lock.executeIfAcquired(eq("storage-purge"), any())).thenAnswer(inv -> {
            ((Runnable) inv.getArgument(1)).run();
            return true;
        });

        StoragePurgeScheduler nodeA = new StoragePurgeScheduler(storagePort, lock, redis);
        StoragePurgeScheduler nodeB = new StoragePurgeScheduler(storagePort, lock, redis);

        nodeA.markForPurge("posters/old-1.png");
        nodeA.markForPurge("https://cdn.example.com/external.png"); // must be ignored

        nodeB.purgePending();

        verify(storagePort).delete("posters/old-1.png");
        verify(storagePort, never()).delete("https://cdn.example.com/external.png");
        assertThat(sharedRedisSet).isEmpty();
    }

    @Test
    void fallsBackToLocalQueueWhenRedisUnavailable() {
        FileStoragePort storagePort = mock(FileStoragePort.class);
        DistributedSchedulerLock lock = mock(DistributedSchedulerLock.class);
        when(lock.executeIfAcquired(eq("storage-purge"), any())).thenAnswer(inv -> {
            ((Runnable) inv.getArgument(1)).run();
            return true;
        });

        StoragePurgeScheduler scheduler = new StoragePurgeScheduler(storagePort, lock);
        scheduler.markForPurge("avatars/tmp.jpg");
        scheduler.purgePending();

        verify(storagePort).delete("avatars/tmp.jpg");
    }
}
