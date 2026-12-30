package com.dawn.web.controller;

import com.dawn.web.job.DataRetentionScheduler;
import com.dawn.web.job.InvariantAuditJob;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Clock;
import java.time.Duration;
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

    private record MockRedis(StringRedisTemplate template, Map<Object, Object> hash, Map<String, String> locks) {}

    private static MockRedis mockSharedRedis() {
        Map<Object, Object> sharedHash = new ConcurrentHashMap<>();
        Map<String, String> sharedLocks = new ConcurrentHashMap<>();
        @SuppressWarnings("unchecked")
        HashOperations<String, Object, Object> hashOps = mock(HashOperations.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valOps = mock(ValueOperations.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.opsForHash()).thenReturn(hashOps);
        when(redis.opsForValue()).thenReturn(valOps);

        doAnswer(inv -> {
            sharedHash.put(inv.getArgument(1), inv.getArgument(2));
            return null;
        }).when(hashOps).put(eq(AdminJobsController.JOB_STATUS_HASH_KEY), any(), any());
        when(hashOps.get(eq(AdminJobsController.JOB_STATUS_HASH_KEY), any()))
                .thenAnswer(inv -> sharedHash.get(inv.getArgument(1)));

        when(valOps.setIfAbsent(anyString(), anyString(), any(Duration.class)))
                .thenAnswer(inv -> sharedLocks.putIfAbsent(inv.getArgument(0), inv.getArgument(1)) == null);
        when(redis.execute(any(), anyList(), any())).thenAnswer(inv -> {
            @SuppressWarnings("unchecked")
            var keys = (java.util.List<String>) inv.getArgument(1);
            String token = inv.getArgument(2);
            return sharedLocks.remove(keys.getFirst(), token) ? 1L : 0L;
        });

        return new MockRedis(redis, sharedHash, sharedLocks);
    }

    @Test
    void jobStatusTriggeredOnNodeAIsVisibleOnNodeBViaSharedRedisHash() {
        MockRedis mr = mockSharedRedis();
        InvariantAuditJob auditJob = mock(InvariantAuditJob.class);
        when(auditJob.runAudit()).thenReturn(true);
        DataRetentionScheduler retentionJob = mock(DataRetentionScheduler.class);
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-29T10:00:00Z"), ZoneOffset.UTC);
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

        AdminJobsController nodeA = new AdminJobsController(auditJob, retentionJob, fixedClock, mr.template(), mapper);
        AdminJobsController nodeB = new AdminJobsController(auditJob, retentionJob, fixedClock, mr.template(), mapper);

        var resp = nodeA.runNow("invariant-audit");
        assertThat(resp.getStatusCode().value()).isEqualTo(202);

        Awaitility.await().atMost(Duration.ofSeconds(3)).untilAsserted(() -> {
            var status = nodeB.list().getData().stream()
                    .filter(s -> "invariant-audit".equals(s.name()))
                    .map(AdminJobsController.JobStatus::status)
                    .findFirst()
                    .orElse("");
            assertThat(status).isEqualTo("SUCCESS");
        });
    }

    @Test
    void concurrentTriggerOnNodeBReturns409ConflictWhileNodeAHoldsLock() throws Exception {
        MockRedis mr = mockSharedRedis();
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        InvariantAuditJob auditJob = mock(InvariantAuditJob.class);
        when(auditJob.runAudit()).thenAnswer(inv -> {
            entered.countDown();
            release.await(5, TimeUnit.SECONDS);
            return true;
        });
        DataRetentionScheduler retentionJob = mock(DataRetentionScheduler.class);
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-29T10:00:00Z"), ZoneOffset.UTC);
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

        AdminJobsController nodeA = new AdminJobsController(auditJob, retentionJob, fixedClock, mr.template(), mapper);
        AdminJobsController nodeB = new AdminJobsController(auditJob, retentionJob, fixedClock, mr.template(), mapper);

        assertThat(nodeA.runNow("invariant-audit").getStatusCode().value()).isEqualTo(202);
        assertThat(entered.await(3, TimeUnit.SECONDS)).isTrue();

        var conflict = nodeB.runNow("invariant-audit");
        assertThat(conflict.getStatusCode().value()).isEqualTo(409);

        release.countDown();
        Awaitility.await().atMost(Duration.ofSeconds(3)).untilAsserted(() ->
                assertThat(mr.locks()).isEmpty());
    }

    @Test
    void schedulerLockLossRecordsSkippedLockedInsteadOfFakeSuccess() {
        MockRedis mr = mockSharedRedis();
        InvariantAuditJob auditJob = mock(InvariantAuditJob.class);
        when(auditJob.runAudit()).thenReturn(false);
        DataRetentionScheduler retentionJob = mock(DataRetentionScheduler.class);
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-29T10:00:00Z"), ZoneOffset.UTC);
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

        AdminJobsController nodeA = new AdminJobsController(auditJob, retentionJob, fixedClock, mr.template(), mapper);
        assertThat(nodeA.runNow("invariant-audit").getStatusCode().value()).isEqualTo(202);

        Awaitility.await().atMost(Duration.ofSeconds(3)).untilAsserted(() -> {
            var status = nodeA.list().getData().stream()
                    .filter(s -> "invariant-audit".equals(s.name()))
                    .map(AdminJobsController.JobStatus::status)
                    .findFirst()
                    .orElse("");
            assertThat(status).isEqualTo("SKIPPED_LOCKED");
        });
    }
}
