package com.dawn.web.controller;

import com.dawn.common.core.constant.security.AuthorizationExpressions;
import com.dawn.common.core.dto.response.ResponseObject;
import com.dawn.web.job.DataRetentionScheduler;
import com.dawn.web.job.InvariantAuditJob;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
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
@Slf4j
public class AdminJobsController {

    public static final String JOB_STATUS_HASH_KEY = "cineplex:admin:jobs:status";

    private final InvariantAuditJob invariantAuditJob;
    private final DataRetentionScheduler dataRetentionScheduler;
    private final Clock clock;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    private final Map<String, JobStatus> localFallback = new ConcurrentHashMap<>();

    public record JobStatus(String name, String schedule, String status, Instant lastRunAt, String lastError) {}

    @Autowired
    public AdminJobsController(
            InvariantAuditJob invariantAuditJob,
            DataRetentionScheduler dataRetentionScheduler,
            Clock clock,
            @Autowired(required = false) StringRedisTemplate stringRedisTemplate,
            ObjectMapper objectMapper) {
        this.invariantAuditJob = invariantAuditJob;
        this.dataRetentionScheduler = dataRetentionScheduler;
        this.clock = clock;
        this.stringRedisTemplate = stringRedisTemplate;
        this.objectMapper = objectMapper;
    }

    AdminJobsController(
            InvariantAuditJob invariantAuditJob,
            DataRetentionScheduler dataRetentionScheduler,
            Clock clock) {
        this(invariantAuditJob, dataRetentionScheduler, clock, null, new ObjectMapper().findAndRegisterModules());
    }

    @GetMapping
    public ResponseObject<List<JobStatus>> list() {
        return ResponseObject.success(List.of(
                readStatus("invariant-audit", "0 45 3 * * *"),
                readStatus("data-retention", "0 15 3 * * *")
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
        writeStatus(running);

        CompletableFuture.runAsync(() -> {
            try {
                action.run();
                writeStatus(new JobStatus(name, schedule, "SUCCESS", Instant.now(clock), null));
            } catch (Exception ex) {
                writeStatus(new JobStatus(name, schedule, "FAILED", Instant.now(clock), ex.getMessage()));
            }
        });

        return ResponseEntity.accepted()
                .body(new ResponseObject<>(HttpStatus.ACCEPTED, "Job accepted", running));
    }

    private JobStatus readStatus(String name, String schedule) {
        if (stringRedisTemplate != null) {
            try {
                Object raw = stringRedisTemplate.opsForHash().get(JOB_STATUS_HASH_KEY, name);
                if (raw instanceof String json) {
                    return objectMapper.readValue(json, JobStatus.class);
                }
            } catch (RuntimeException | JsonProcessingException e) {
                log.warn("Failed to read job status '{}' from Redis; falling back to local cache", name, e);
            }
        }
        return localFallback.getOrDefault(name, new JobStatus(name, schedule, "IDLE", null, null));
    }

    private void writeStatus(JobStatus status) {
        localFallback.put(status.name(), status);
        if (stringRedisTemplate == null) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(status);
            stringRedisTemplate.opsForHash().put(JOB_STATUS_HASH_KEY, status.name(), json);
        } catch (RuntimeException | JsonProcessingException e) {
            log.warn("Failed to persist job status '{}' to Redis", status.name(), e);
        }
    }
}
