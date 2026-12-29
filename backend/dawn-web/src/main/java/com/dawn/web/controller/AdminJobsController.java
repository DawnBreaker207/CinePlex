package com.dawn.web.controller;

import com.dawn.common.core.constant.security.AuthorizationExpressions;
import com.dawn.common.core.dto.response.ResponseObject;
import com.dawn.web.job.DataRetentionScheduler;
import com.dawn.web.job.InvariantAuditJob;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

@RestController
@RequestMapping("/admin/jobs")
@PreAuthorize(AuthorizationExpressions.ROLE_ADMIN)
@RequiredArgsConstructor
public class AdminJobsController {

    private final InvariantAuditJob invariantAuditJob;
    private final DataRetentionScheduler dataRetentionScheduler;
    private final Clock clock;

    private final Map<String, JobStatus> statuses = new ConcurrentHashMap<>();

    public record JobStatus(String name, String schedule, String status, Instant lastRunAt, String lastError) {}

    @GetMapping
    public ResponseObject<List<JobStatus>> list() {
        return ResponseObject.success(List.of(
                statuses.getOrDefault("invariant-audit", new JobStatus("invariant-audit", "0 45 3 * * *", "IDLE", null, null)),
                statuses.getOrDefault("data-retention", new JobStatus("data-retention", "0 15 3 * * *", "IDLE", null, null))
        ));
    }

    @PostMapping("/{name}/run")
    public ResponseEntity<ResponseObject<JobStatus>> runNow(@PathVariable String name) {
        String schedule;
        Runnable action;
        switch (name) {
            case "invariant-audit" -> {
                schedule = "0 45 3 * * *";
                action = invariantAuditJob::runAudit;
            }
            case "data-retention" -> {
                schedule = "0 15 3 * * *";
                action = dataRetentionScheduler::purgeExpiredOperationalRows;
            }
            default -> {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(new ResponseObject<>(HttpStatus.NOT_FOUND, "Unknown job: " + name, null));
            }
        }

        Instant started = Instant.now(clock);
        JobStatus running = new JobStatus(name, schedule, "RUNNING", started, null);
        statuses.put(name, running);

        CompletableFuture.runAsync(() -> {
            try {
                action.run();
                statuses.put(name, new JobStatus(name, schedule, "SUCCESS", Instant.now(clock), null));
            } catch (Exception ex) {
                statuses.put(name, new JobStatus(name, schedule, "FAILED", Instant.now(clock), ex.getMessage()));
            }
        });

        return ResponseEntity.accepted()
                .body(new ResponseObject<>(HttpStatus.ACCEPTED, "Job accepted", running));
    }
}
