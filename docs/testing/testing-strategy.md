# Chiến lược Kiểm thử CinePlex (ISO/IEC/IEEE 29119)

| Mục | Nội dung |
|---|---|
| Tài liệu | `docs/testing/testing-strategy.md` |
| Cập nhật | 2026-12-29 |
| Nguyên tắc | Bằng chứng tái lập trên DB/Redis thật — **không** dùng mock/`ConcurrentHashMap` giả lập để chứng minh khóa hoặc SQL |

## 1. Bất biến hệ thống (Invariants I1–I4)
Mọi bài kiểm thử đồng thời, dọn rác và đối soát phải đảm bảo:

| Mã | Bất biến | Cách kiểm chứng |
|---|---|---|
| **I1** | Không tồn tại 2 đơn/user cùng giữ hoặc có vé trên cùng 1 `seat_instance` (`winners == 1`, không dùng `>= 1`) | `SeatHoldLuaRaceIT`, `UNIQUE KEY uk_ticket_seat_instance`, `seat-hold-race.js` |
| **I2** | `reservation CONFIRMED` ⇔ `payment PAID`, ghế `BOOKED` ⇔ có `ticket`, không có `ticket` trên ghế `AVAILABLE` | `InvariantAuditJob` (gauge `cineplex.invariant.anomalies == 0`) |
| **I3** | Dữ liệu rác được dọn đúng hạn (`outbox SENT`, `processed_events`, `refresh_token` > 30d; `reservation EXPIRED/CANCELED` không chứng từ > 90d), **giữ** `outbox FAILED` & chứng từ tài chính | `DataRetentionSchedulerIT` (MySQL 8.4 + Flyway `V1..V16`) |
| **I4** | Đường đọc nóng không hồi quy N+1 SQL & Cache L1/L2 đồng bộ giữa nhiều node | `QueryCountIT`, `TwoTierCacheTest`, Redis Pub/Sub `cineplex:cache:evict` |

## 2. Phân tầng kiểm thử & cách chạy

| Cấp | Phạm vi | Công cụ / Class đại diện | Lệnh chạy |
|---|---|---|---|
| **Unit** | Policy, state machine, validation, cache coercion, job locks | JUnit 5, Mockito, Awaitility (`TwoTierCacheTest`, `AdminJobsControllerTest`, `StoragePurgeSchedulerTest`, `ControllerValidationTest`) | `.\mvnw.cmd test` |
| **Kiến trúc & Bảo mật** | Ranh giới module, cấm raw `hasAnyRole`, ma trận phân quyền, OpenAPI snapshot, Flyway parity `V1..V16` | `ModularArchitectureTest`, `SecurityAuditMatrixTest`, `OpenApiContractSnapshotTest`, `SchemaParityAndConstraintTest` | `.\mvnw.cmd test -pl dawn-web` |
| **Integration (DB/Redis thật)** | Lightweight `SharedContainers` (`mysql:8.4.5` + `redis:7-alpine`, không boot full `@SpringBootTest`) — Flyway thật, Lua thật, đếm SQL thật | `@Tag("integration")`: `SeatHoldLuaRaceIT`, `DataRetentionSchedulerIT`, `QueryCountIT` | `.\mvnw.cmd test -Pintegration -pl dawn-booking,dawn-web` |
| **Frontend Unit** | Store, directive, guard, component | Karma / Jasmine (`*.spec.ts`) | `npm test -- --watch=false` |
| **E2E UI** | Luồng đặt vé, admin UI, responsive | Playwright (`frontend/e2e/`) | `npx playwright test` |
| **Tải & Đua (k6)** | Read baseline, burst 500–1000 VUs đua 1 ghế (`count==1`), soak test, SSE token burst | `infra/k6/cineplex-load.js`, `seat-hold-race.js`, `soak-and-race.js`, `sse-fanout-load.js` | `k6 run infra/k6/<script>.js` |
| **Chaos** | Kill backend (`chaos-hold-drill.ps1`), ngắt Redis (`chaos-redis-drill.ps1`) | PowerShell scripts trong `infra/scripts/` | `.\infra\scripts\chaos-redis-drill.ps1` |

## 3. Ma trận tình huống kiểm thử (nhóm A–F)

### A. Đồng thời & Đua (Race Conditions)
| Mã | Tình huống | Kỳ vọng | Kiểm chứng |
|---|---|---|---|
| **A1** | 30 user cùng giữ 1 ghế đồng thời qua Redis Lua | `winners == 1`, `conflicts == 29` | `SeatHoldLuaRaceIT` |
| **A2** | User khác dùng epoch mới hơn cố cướp hoặc mở khóa ghế | Từ chối (`0`), chủ ghế refresh & unlock thành công (`1`) | `SeatHoldLuaRaceIT` |
| **A3** | Flash-sale 500–1000 VUs cùng bấm giữ 1 ghế qua HTTP | `seat_hold_winners == 1`, `seat_hold_5xx == 0` | `infra/k6/seat-hold-race.js` |
| **A4** | 2 node admin cùng bấm `POST /admin/jobs/{name}/run` | Node sau nhận `409 Conflict`; thua `DistributedSchedulerLock` ghi `SKIPPED_LOCKED` (không ghi `SUCCESS` giả) | `AdminJobsControllerTest` |

### B. Thanh toán & Bất biến DB
| Mã | Tình huống | Kỳ vọng | Kiểm chứng |
|---|---|---|---|
| **B1** | Double submit thanh toán / webhook replay | `@DistributedIdempotent(failClosed=true)` + `setIfAbsent` nonce + `uk_payment_one_paid_per_reservation` | `PaymentServiceImplTest`, `VietQrHandlerTest` |
| **B2** | `ExpirationJob` chạy trùng lúc callback thanh toán | `@Version` từ chối ghi đè, không chuyển `CONFIRMED` về `EXPIRED` | `ExpirationJob` + `InvariantAuditJob` |

### C. Dọn dữ liệu rác & Schema Retention
| Mã | Tình huống | Kỳ vọng | Kiểm chứng |
|---|---|---|---|
| **C1** | `refresh_token` cũ (`revoked_at IS NOT NULL` hoặc hết hạn) | Xóa theo chunk `500`, giữ token còn hiệu lực | `DataRetentionSchedulerIT` |
| **C2** | `outbox` `SENT` cũ vs `FAILED` cũ | Xóa `SENT`, **giữ `FAILED`** để điều tra/alert | `DataRetentionSchedulerIT` |
| **C3** | `reservation` `EXPIRED`/`CANCELED` > 90 ngày | Chỉ xóa đơn không có `ticket`/`payment`/`combo_orders`/`reservation_combos`; giữ `CONFIRMED` | `DataRetentionSchedulerIT` |
| **C4** | Index `V16` (`idx_outbox_status_updated`, `idx_processed_events_at`, `idx_refresh_token_created_expiry`) | Tồn tại trong `information_schema.STATISTICS` | `DataRetentionSchedulerIT`, `SchemaParityAndConstraintTest` |

### D. Validation & API Contract
| Mã | Tình huống | Kỳ vọng | Kiểm chứng |
|---|---|---|---|
| **D1** | `/showtime/batch` và `/user/batch` gửi `[]` hoặc `> 100` ID | Bị chặn bởi `@NotEmpty @Size(max = 100)` (`400`) | `ControllerValidationTest` |
| **D2** | `/user/update/{id}/status` body `null`, `/user/me/notification-preferences` body `null` | Bị chặn (`400`) | `ControllerValidationTest` |
| **D3** | Schema OpenAPI thay đổi không chủ đích | Bị phát hiện bởi snapshot test | `OpenApiContractSnapshotTest` |

### E. Hiệu năng & N+1
| Mã | Tình huống | Kỳ vọng | Kiểm chứng |
|---|---|---|---|
| **E1** | Đọc sơ đồ ghế 40 ghế (`SeatReadQueryService.findSeatsFast`) | Đúng `1` câu SQL JOIN (zero N+1) | `QueryCountIT` |
| **E2** | Soak test giữ ổn định kết nối & bộ nhớ | `http_req_failed < 1%`, `p(95) < 250ms` | `infra/k6/soak-and-race.js` |

### F. Chịu lỗi (Chaos) & Đa node
| Mã | Tình huống | Kỳ vọng | Kiểm chứng |
|---|---|---|---|
| **F1** | Redis dừng đột ngột | `/pricing` & `/seats/showtime/1` vẫn trả `200` (fail-open); phục hồi sau khi bật lại Redis | `infra/scripts/chaos-redis-drill.ps1` |
| **F2** | Kill đột ngột process backend | Tự hồi phục sau restart | `infra/scripts/chaos-hold-drill.ps1` |
| **F3** | Cache L1/L2 + Pub/Sub invalidation đa node | Evict ở Node A xóa L1 trên Node B, coerce JSON về typed array record chính xác | `TwoTierCacheTest` |

## 4. Giới hạn hiện tại (trung thực)
- Benchmark `k6` local (1 node + 1 DB) không thay thế stress test staging nhiều replica có latency mạng & dữ liệu hàng triệu dòng.
- `SeatHoldLuaRaceIT` & `DataRetentionSchedulerIT` chạy trên container nhẹ (`SharedContainers`) — chưa boot full `@SpringBootTest` security/filter chain để giữ nhẹ RAM khi dev.
- `sse-fanout-load.js` cần tăng `ulimit -n` trên môi trường staging nếu test hàng nghìn kết nối SSE mở đồng thời.
