package com.dawn.web.job;

import com.dawn.common.core.scheduling.DistributedSchedulerLock;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class InvariantAuditJobTest {

    @Test
    void recordsGaugeForDetectedAnomalies() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        DistributedSchedulerLock lock = mock(DistributedSchedulerLock.class);
        SimpleMeterRegistry registry = new SimpleMeterRegistry();

        doAnswer(inv -> {
            ((Runnable) inv.getArgument(1)).run();
            return null;
        }).when(lock).executeIfAcquired(eq("invariant-audit-job"), any(Runnable.class));

        when(jdbc.queryForObject(anyString(), eq(Long.class), any())).thenReturn(0L, 1L, 0L, 2L);

        InvariantAuditJob job = new InvariantAuditJob(jdbc, lock, registry);
        job.runAudit();

        assertThat(registry.get("cineplex.invariant.anomalies").gauge().value()).isEqualTo(3.0);
    }

    @Test
    void recordsZeroWhenAllInvariantsPass() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        DistributedSchedulerLock lock = mock(DistributedSchedulerLock.class);
        SimpleMeterRegistry registry = new SimpleMeterRegistry();

        doAnswer(inv -> {
            ((Runnable) inv.getArgument(1)).run();
            return null;
        }).when(lock).executeIfAcquired(eq("invariant-audit-job"), any(Runnable.class));

        when(jdbc.queryForObject(anyString(), eq(Long.class), any())).thenReturn(null);

        InvariantAuditJob job = new InvariantAuditJob(jdbc, lock, registry);
        job.runAudit();

        assertThat(registry.get("cineplex.invariant.anomalies").gauge().value()).isEqualTo(0.0);
    }
}
