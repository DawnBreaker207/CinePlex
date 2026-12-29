package com.dawn.web.controller;

import com.dawn.web.job.DataRetentionScheduler;
import com.dawn.web.job.InvariantAuditJob;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AdminJobsControllerTest {

    @Test
    void jobStatusTriggeredOnNodeAIsVisibleOnNodeBViaSharedRedisHash() throws Exception {
        Map<Object, Object> sharedHash = new ConcurrentHashMap<>();
        @SuppressWarnings("unchecked")
        HashOperations<String, Object, Object> hashOps = mock(HashOperations.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.opsForHash()).thenReturn(hashOps);
        doAnswer(inv -> {
            sharedHash.put(inv.getArgument(1), inv.getArgument(2));
            return null;
        }).when(hashOps).put(eq(AdminJobsController.JOB_STATUS_HASH_KEY), any(), any());
        when(hashOps.get(eq(AdminJobsController.JOB_STATUS_HASH_KEY), any())).thenAnswer(inv -> sharedHash.get(inv.getArgument(1)));

        CountDownLatch finished = new CountDownLatch(1);
        InvariantAuditJob auditJob = mock(InvariantAuditJob.class);
        doAnswer(inv -> {
            finished.countDown();
            return null;
        }).when(auditJob).runAudit();
        DataRetentionScheduler retentionJob = mock(DataRetentionScheduler.class);
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-29T10:00:00Z"), ZoneOffset.UTC);
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

        AdminJobsController nodeA = new AdminJobsController(auditJob, retentionJob, fixedClock, redis, mapper);
        AdminJobsController nodeB = new AdminJobsController(auditJob, retentionJob, fixedClock, redis, mapper);

        var resp = nodeA.runNow("invariant-audit");
        assertThat(resp.getStatusCode().value()).isEqualTo(202);
        assertThat(finished.await(5, TimeUnit.SECONDS)).isTrue();

        // Wait briefly for the async status write immediately after action.run()
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        String statusOnNodeB = "";
        while (System.nanoTime() < deadline) {
            var list = nodeB.list().getData();
            statusOnNodeB = list.stream()
                    .filter(s -> "invariant-audit".equals(s.name()))
                    .map(AdminJobsController.JobStatus::status)
                    .findFirst()
                    .orElse("");
            if ("SUCCESS".equals(statusOnNodeB)) {
                break;
            }
            Thread.sleep(20);
        }

        assertThat(statusOnNodeB).isEqualTo("SUCCESS");
    }
}
