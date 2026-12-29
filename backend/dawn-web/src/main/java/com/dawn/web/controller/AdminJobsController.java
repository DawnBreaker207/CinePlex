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
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;

@RestController
@RequestMapping("/admin/jobs")
@PreAuthorize(AuthorizationExpressions.ROLE_ADMIN)
@Slf4j
public class AdminJobsController {

    public static final String JOB_STATUS_HASH_KEY = "cineplex:admin:jobs:status";
    public static final String JOB_LOCK_PREFIX = "cineplex:admin:jobs:lock:";
    private static final Duration JOB_LOCK_TTL = Duration.ofMinutes(5);
    private static final DefaultRedisScript<Long> RELEASE_LOCK_IF_OWNER = new DefaultRedisScript<>(
            "if redis.call('GET', KEYS[1]) == ARGV[1] then return redis.call('DEL', KEYS[1]) else return 0 end",
            Long.class);

    private final InvariantAuditJob invariantAuditJob;
    private final DataRetentionScheduler dataRetentionScheduler;
    private final Clock clock;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    private final Map<String, JobStatus> localFallback = new ConcurrentHashMap<>();
    private final Map<String, String> localLocks = new ConcurrentHashMap<>();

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
        BooleanSupplier action;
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

        String lockToken = UUID.randomUUID().toString();
        if (!tryAcquireRunLock(name, lockToken)) {
            JobStatus current = readStatus(name, schedule);
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new ResponseObject<>(HttpStatus.CONFLICT, "Job is already running: " + name, current));
        }

        Instant started = Instant.now(clock);
        JobStatus running = new JobStatus(name, schedule, "RUNNING", started, null);
        writeStatus(running);

        CompletableFuture.runAsync(() -> {
            try {
                boolean executed = action.getAsBoolean();
                if (executed) {
                    writeStatus(new JobStatus(name, schedule, "SUCCESS", Instant.now(clock), null));
                } else {
                    log.info("Job {} skipped because scheduler lock is held by another node", name);
                    writeStatus(new JobStatus(name, schedule, "SKIPPED_LOCKED", Instant.now(clock), null));
                }
            } catch (Exception ex) {
                writeStatus(new JobStatus(name, schedule, "FAILED", Instant.now(clock), ex.getMessage()));
            } finally {
                releaseRunLock(name, lockToken);
            }
        });

        return ResponseEntity.accepted()
                .body(new ResponseObject<>(HttpStatus.ACCEPTED, "Job accepted", running));
    }

    private boolean tryAcquireRunLock(String name, String token) {
        if (stringRedisTemplate != null) {
            try {
                Boolean acquired = stringRedisTemplate.opsForValue()
                        .setIfAbsent(JOB_LOCK_PREFIX + name, token, JOB_LOCK_TTL);
                return Boolean.TRUE.equals(acquired);
            } catch (RuntimeException e) {
                log.warn("Redis unavailable while acquiring job lock '{}'; falling back to local lock", name, e);
            }
        }
        return localLocks.putIfAbsent(name, token) == null;
    }

    private void releaseRunLock(String name, String token) {
        localLocks.remove(name, token);
        if (stringRedisTemplate == null) {
            return;
        }
        try {
            stringRedisTemplate.execute(RELEASE_LOCK_IF_OWNER, List.of(JOB_LOCK_PREFIX + name), token);
        } catch (RuntimeException e) {
            log.warn("Failed to release job lock '{}'", name, e);
        }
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
