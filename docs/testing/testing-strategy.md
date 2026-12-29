# CinePlex Testing Strategy (`docs/testing/testing-strategy.md`)

> ISO/IEC/IEEE 29119 testing strategy grounded in reproducible evidence on real MySQL 8.4.5 and Redis 7 containers (no mock locks or fake SQL).

## 1. System Invariants (`I1`–`I4`)

Every concurrency, retention, and reconciliation test must uphold:

| ID | Invariant | Verification |
| --- | --- | --- |
| **I1** | At most one booking/user can hold or ticket a given `seat_instance` (`winners == 1`, never `>= 1`) | `SeatHoldLuaRaceIT`, `UNIQUE KEY uk_ticket_seat_instance`, `seat-hold-race.js` |
| **I2** | `reservation CONFIRMED` <=> `payment PAID`, `BOOKED` seat <=> `ticket` exists, no `ticket` on `AVAILABLE` seat | `InvariantAuditJob` (gauge `cineplex.invariant.anomalies == 0`) |
| **I3** | Stale ephemeral data is purged on schedule (`outbox SENT`, `processed_events`, `refresh_token` > 30d; unreferenced `reservation EXPIRED/CANCELED` > 90d), while `outbox FAILED` & financial records are retained | `DataRetentionSchedulerIT` (MySQL 8.4 + Flyway `V1..V18`) |
| **I4** | Hot read paths do not regress into N+1 SQL and L1/L2 caches invalidate across nodes | `QueryCountIT`, `TwoTierCacheTest`, Redis Pub/Sub `cineplex:cache:evict` |

## 2. Test Pyramid & Commands

| Layer | Scope | Key Tools / Classes | Command |
| --- | --- | --- | --- |
| **Unit** | Policy, state machine, validation, cache coercion, job locks | JUnit 5, Mockito, Awaitility (`TwoTierCacheTest`, `AdminJobsControllerTest`, `StoragePurgeSchedulerTest`, `ControllerValidationTest`) | `.\mvnw.cmd test` |
| **Architecture & Security** | Module boundaries, no raw `hasAnyRole`, RBAC matrix, OpenAPI snapshot, Flyway `V1..V18` parity | `ModularArchitectureTest`, `SecurityAuditMatrixTest`, `SecurityGapPentestTest`, `OpenApiContractSnapshotTest`, `SchemaParityAndConstraintTest` | `.\mvnw.cmd test -pl dawn-web` |
| **Integration (Real DB/Redis)** | Lightweight `SharedContainers` (`mysql:8.4.5` on `tmpfs` + `redis:7-alpine`) — real Flyway, real Lua, real SQL query counts | `@Tag("integration")`: `SeatHoldLuaRaceIT`, `DataRetentionSchedulerIT`, `QueryCountIT` | `.\mvnw.cmd test-compile failsafe:integration-test failsafe:verify -Pintegration -pl dawn-web` |
| **Frontend Unit** | Stores, directives, guards, interceptors, components | Karma / Jasmine (`*.spec.ts`) | `npx.cmd ng test --watch=false --browsers=ChromeHeadless` |
| **E2E UI** | Booking flow, admin UI, Light/Dark responsiveness | Playwright (`frontend/e2e/`) | `npx.cmd playwright test` |
| **Load & Race (k6)** | Read baseline, 500–1000 VUs racing 1 seat (`count==1`), soak test, SSE token burst | `infra/k6/cineplex-load.js`, `seat-hold-race.js`, `soak-and-race.js`, `sse-fanout-load.js` | `k6 run infra/k6/<script>.js` |
| **Chaos** | Kill backend (`chaos-hold-drill.ps1`), stop Redis (`chaos-redis-drill.ps1`) | PowerShell scripts in `infra/scripts/` | `.\infra\scripts\chaos-redis-drill.ps1` |

## 3. Scenario Matrix (Groups A–F)

### A. Concurrency & Race Conditions
| ID | Scenario | Expected Outcome | Verified By |
| --- | --- | --- | --- |
| **A1** | 30 concurrent users hold 1 seat via Redis Lua | `winners == 1`, `conflicts == 29` | `SeatHoldLuaRaceIT` |
| **A2** | Another user tries higher epoch hijack or unlock | Rejected (`0`), owner refresh & unlock succeeds (`1`) | `SeatHoldLuaRaceIT` |
| **A3** | Flash-sale 500–1000 VUs racing 1 seat over HTTP | `seat_hold_winners == 1`, `seat_hold_5xx == 0` | `infra/k6/seat-hold-race.js` |
| **A4** | Two admin nodes trigger `POST /admin/jobs/{name}/run` simultaneously | Loser gets `409 Conflict`; lock loser records `SKIPPED_LOCKED` (never fake `SUCCESS`) | `AdminJobsControllerTest` |

### B. Payments & DB Invariants
| ID | Scenario | Expected Outcome | Verified By |
| --- | --- | --- | --- |
| **B1** | Double payment submit / webhook replay | `@DistributedIdempotent(failClosed=true)` + `setIfAbsent` nonce + `uk_payment_one_paid_per_reservation` | `PaymentServiceImplTest`, `VietQrHandlerTest` |
| **B2** | `ExpirationJob` overlaps payment callback | `@Version` rejects stale overwrite, never moves `CONFIRMED` to `EXPIRED` | `ExpirationJob` + `InvariantAuditJob` |

### C. Retention & Schema Cleanup
| ID | Scenario | Expected Outcome | Verified By |
| --- | --- | --- | --- |
| **C1** | Aged `refresh_token` (`revoked_at IS NOT NULL` or expired) | Purged in `500`-row chunks; active tokens preserved | `DataRetentionSchedulerIT` |
| **C2** | Aged `outbox` `SENT` vs `FAILED` | Purges `SENT`, **retains `FAILED`** for investigation | `DataRetentionSchedulerIT` |
| **C3** | `reservation` `EXPIRED`/`CANCELED` > 90 days | Purges only rows without `ticket`/`payment`/`combo_orders`/`reservation_combos`; keeps `CONFIRMED` | `DataRetentionSchedulerIT` |
| **C4** | `V16` indexes (`idx_outbox_status_updated`, `idx_processed_events_at`, `idx_refresh_token_created_expiry`) | Present in `information_schema.STATISTICS` | `DataRetentionSchedulerIT`, `SchemaParityAndConstraintTest` |

### D. Validation & API Contracts
| ID | Scenario | Expected Outcome | Verified By |
| --- | --- | --- | --- |
| **D1** | `/showtime/batch` & `/user/batch` with `[]` or `> 100` IDs | Rejected by `@NotEmpty @Size(max = 100)` (`400`) | `ControllerValidationTest` |
| **D2** | `/user/update/{id}/status` or `/user/me/notification-preferences` with `null` body | Rejected (`400`) | `ControllerValidationTest` |
| **D3** | Unintended OpenAPI schema drift | Caught by snapshot comparison | `OpenApiContractSnapshotTest` |

### E. Performance & N+1 Prevention
| ID | Scenario | Expected Outcome | Verified By |
| --- | --- | --- | --- |
| **E1** | Load 40-seat showtime map (`SeatReadQueryService.findSeatsFast`) | Exactly `1` SQL JOIN (zero N+1) | `QueryCountIT` |
| **E2** | Soak test under sustained connection/memory pressure | `http_req_failed < 1%`, `p(95) < 250ms` | `infra/k6/soak-and-race.js` |

### F. Chaos & Multi-Node Resilience
| ID | Scenario | Expected Outcome | Verified By |
| --- | --- | --- | --- |
| **F1** | Redis stops abruptly | `/pricing` & `/seats/showtime/1` still return `200` (fail-open); recovers when Redis restarts | `infra/scripts/chaos-redis-drill.ps1` |
| **F2** | Abrupt backend process kill | Clean recovery after restart | `infra/scripts/chaos-hold-drill.ps1` |
| **F3** | Multi-node L1/L2 cache + Pub/Sub invalidation | Node A eviction clears Node B L1; JSON coerces cleanly to typed record arrays | `TwoTierCacheTest` |

## 4. Known Boundaries
- Local `k6` runs (single node + single DB) do not replace multi-replica staging load tests with network latency and multi-million-row datasets.
- `SeatHoldLuaRaceIT` & `DataRetentionSchedulerIT` use lightweight `SharedContainers` rather than full `@SpringBootTest` security filter chains to keep local dev memory usage low.
- `sse-fanout-load.js` requires raising `ulimit -n` in staging when testing thousands of concurrent SSE streams.
