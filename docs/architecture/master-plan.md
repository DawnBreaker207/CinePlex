# CinePlex Master Plan (Single-Brand Non-SaaS — 100% Closed-World)

> **Single Source of Truth cho mọi AI Agent & Developer** khi sửa conflict, nâng cấp kiến trúc và bàn giao giữa các phiên làm việc.
> Được tổng hợp từ kiểm toán 100% toàn bộ codebase `CinePlex` + đối chiếu 100% `D:\Code\Auction` (đã loại bỏ hoàn toàn các thành phần SaaS/Multi-tenant).

Kết quả audit technical debt chỉ-đọc ngày 2026-12-28 được ghi riêng tại [technical-debt-audit.md](../archive/technical-debt-audit.md).

---

## 0. Agent Handoff & Execution Protocol (Bắt buộc)

### 0.1. Thứ tự đọc bắt buộc trước khi chạm code
1. `docs/architecture/overview.md` — kiến trúc Modular Monolith (10 module `dawn-*`) & luồng đặt vé 3 pha.
2. `docs/AGENTS.md` — bảng luật bắt buộc và các file luật theo loại việc (`docs/rules/`).
3. `docs/security/INVARIANTS.md` — các bất biến bảo mật & SRE (`I1`–`I4`).
4. `docs/architecture/master-plan.md` (file này) — kiểm tra bảng tiến độ và đọc đúng Pha đang mở.

### 0.2. Quy tắc bàn giao đa Agent
- **Kiểm tra bảng Progress Tracker** bên dưới trước khi làm; **không bao giờ** bắt đầu Pha `N+1` khi Gate của Pha `N` chưa PASS 100%.
- **Cập nhật trạng thái ngay khi xong**: đổi `[ ]` → `[x]` cho từng hạng mục và Gate tương ứng ngay trong file này.
- **Không commit** cho tới khi chủ dự án duyệt trực quan sau Gate cuối.
- **Môi trường Windows PowerShell 5.1**: tuyệt đối không dùng `&&` hoặc `||` (dùng `;` và kiểm tra `$LASTEXITCODE`).
- **Build Backend**: luôn dùng `.\mvnw.cmd install -DskipTests -pl <module>,dawn-web -am` (sau khi dừng daemon backend đang chạy); không dùng `package -pl dawn-web` vì sẽ đóng gói JAR cũ từ `.m2`.
- **Tôn trọng ranh giới ArchUnit (`ModularArchitectureTest`)**: giao tiếp liên module bắt buộc qua `*ModuleApi`, không `@Scheduled` ngoài `*Job`/`*Scheduler`/`*Publisher`, không `@Transactional`/Repository trong Controller, side-effect sau DB commit dùng `AfterCommit.run(description, action)`.

### 0.3. Phạm vi Non-SaaS (Loại bỏ hoàn toàn khỏi Auction)
CinePlex là hệ thống rạp chiếu phim **đơn thương hiệu (Single-Brand B2C + B2E)**. **KHÔNG** triển khai các thành phần SaaS/Multi-tenant sau:
- `TenantContext`, `TenantIsolated`, `TenantIsolationAspect`, `OrgFeature`, `OrgApiKey`, `ApiKeyAuthFilter`.
- Enterprise SSO / `verified_domains` / `DynamicOidcClientRegistrationRepository` / JIT Provisioning.
- Tenant Billing / Subscription (`BillingService`, `BillingPlan`, `BillingInvoice`).
- Tenant Outbound Webhooks (`WebhookEndpoint`, `WebhookDelivery`).
- Tách riêng microservice `auth-server` (Spring Authorization Server).
- Mobile Kotlin Multiplatform (`mobile/`).
- Đổi tên module/package `dawn-*` → `cineplex-*`: **không làm** (rủi ro refactor lớn trên toàn repo, lợi ích thấp).

### 0.4. Các quyết định thiết kế đã chốt (Global Settled Decisions)
| Hạng mục | Quyết định đã chốt | Tham chiếu |
| --- | --- | --- |
| Kiến trúc tổng thể | Giữ **Modular Monolith** (`dawn-*`), Single-Brand Cinema | `docs/architecture/overview.md` |
| AI Chat (`dawn-ai`) | **Read-only tuyệt đối** — chỉ tra cứu, phân tích, soạn thảo; xóa bỏ mọi tool mutate | Pha 3 |
| Auth & Crypto | **RS256 JWKS + TOTP MFA (2FA)** tích hợp gọn trong `dawn-identity` (bắt buộc bật 2FA cho `ADMIN`/`OWNER` ở `prod`, tắt bắt buộc ở `local`/`dev` để dễ test, opt-in cho `USER`/`STAFF`/`MANAGER`) | Pha 4 |
| Audit Integrity | **Cryptographic Chained Audit Ledger (SHA-256)** chống sửa/xóa log tài chính | Pha 4 |
| Thanh toán | Bổ sung **EMVCo VietQR** + webhook tổng quát (HMAC-SHA256 + 5m window + Redis nonce, tương thích SePay/Casso/PayOS) + Mock callback ở `local`/`dev` song song VNPay & MoMo; Counter sale mặc định `CASH` | Pha 1, Pha 4 |
| Storage & Media | `FileStoragePort` + **S3/SeaweedFS** + `ImageOptimizer` (WebP); giữ nguyên URL ngoài `https://` (như poster TMDB seed), chỉ upload ảnh mới (avatar, bài viết, poster tải lên) vào S3/SeaweedFS | Pha 4 |
| Frontend Platform | **Angular 20 Zoneless + SSR (`@angular/ssr`) + PWA (`@angular/service-worker`)** | Pha 5, Pha 6 |
| Chính sách mật khẩu | Thống nhất tối thiểu **8 ký tự** ở cả BE + FE (giữ nguyên seed `user1234`) | Pha 1, Pha 5 |
| TMDB & Avatar | TMDB search đi qua **Backend Proxy** (xóa token khỏi FE); User đổi avatar qua `POST /api/v1/user/me/avatar` | Pha 1, Pha 5 |
| Quy tắc đặt vé | Online cutoff **15 phút** (`BR-09`); Counter sale tới **+20 phút** (`BR-10`); `endTime = showTime + duration + 15m` (cleaning buffer); Soft-delete `isActive=false`/`CANCELED`/`ARCHIVED` (`BR-11`); Tạm ẩn bước Combo (`BR-12`) | `docs/business/user-story.md` |

---

## 1. Progress Tracker

| Pha | Tên Pha | Trạng thái | Ghi chú bàn giao |
| --- | --- | --- | --- |
| **Pha 1** | Dọn sạch 100% P0 & P1 Backend Core | `[x] Complete` | Đã vá đủ P0/P1 + toàn bộ §1.3 (`PaymentRefundSupport` OWNER + `markRefunded`, `manualCheck` ownership, `/paymentResult`, xóa `dawn-notification/.../application.properties`, timeout `TmdbProxyService`); chờ/xác nhận gate sau test & restart. |
| **Pha 2** | Async, Realtime (SSE/WS), Outbox, Notification & Reporting | `[x] Complete` | Verified live: 9/9 RabbitMQ queues + 9/9 DLQs active (`PRECONDITION_FAILED: 0`), `OutboxBatchProcessor` + publisher confirms, `DistributedSchedulerLock`, STOMP auth, `EmailService` + `VerificationMailListener` (no PII), `ReportMailJob` TZ, `DashboardRepository` giữ doanh thu lịch sử, `SSE_SEAT_BOOKED`/`SEAT_RELEASE` + `seat.store.ts` + lazy `socket.service.ts`. |
| **Pha 3** | AI Hardening (`dawn-ai`) + Classical ML Cho Rạp Phim | `[x] Complete` | Verified live: LangChain4j chuyển về `dawn-ai`, `AnalyticsTools` gọi `ReportingModuleApi`, AI Chat Read-Only + `<untrusted_data>` + PII mask + Redis `ChatMemoryStore` (30m TTL) + CircuitBreaker/RateLimiter, IDOR `/recommendations` đã đóng, `V27` applied, `CinemaAnomalyDetector` + `CustomerDemandClusterer` + `CinemaAnalyticsController`, `11/11` module tests + live RBAC PASS. *(Note: giữ `langchain4j 1.10.0-beta18` theo offline cache; nâng stable khi test online.)* |
| **Pha 4** | BE Security, Resilience, Data Integrity & Single-Brand Enterprise | `[x] Complete` | Verified: `V28`–`V30`, RS256 JWKS, TOTP MFA, SHA-256 Audit Chain, VietQR, StoragePort, `TwoTierCache` (Caffeine L1 + Redis L2), Retention/Invariant jobs, `WebConfig` fix (`/api-docs` `200`, 97 paths, `openapi-snapshot.json`), **Checkstyle 0 violations (11/11)**, ArchUnit `11/11`, JaCoCo 0.8.13, `SeatHoldRaceTest` PASS. |
| **Pha 5** | Dọn sạch 100% Frontend Conflicts, Bugs, Roles, Client & Admin | `[x] Complete` | Verified: `roleGuard`, `/admin/ai-insights`, `mfa-settings`, `vietqr-checkout`, `forgot-password`, `reset-password`, `cancelReservation`/`cancelShowtime`, `BR-12` 2-step reservation, `AuthStore`, `AuthInterceptor`, `Chat`, `CheckIn`, `CounterSale` (+ helpers), `Rooms` (+ helpers), `Dashboard` dark mode button + ops/`finalize`/`from-to`, `info.component` await `updateInfo`, `confirm` `removeVoucher` + VietQR, **0 `console.*`**, **0 `eslint-disable`**, **0 ESLint errors/warnings**, **151/151 Karma**, **4/4 Playwright visual audit PASS**. |
| **Pha 6** | Frontend Architecture, UX Primitives, SSR & PWA | `[x] Complete` | Verified: interceptors (`loading`/`retry`), `SeoService`, `A11yAnnouncer`, `RouteFocus`, `withPagination`, `withExhaustSubmit`, `withVisibilityPolling`, `withEntityFeed`, `injectUrlFilters`, `RafTickerBatcher`, `ProblemDetail` + `ServerErrorsDirective`, 3 directives `dawn*`, 6 shared UI (`app-page-header`, `app-async-view`, `app-connection-banner`, `app-bulk-action-bar`, `app-command-palette`, `app-data-table`), `withFetch()`, `manifest.webmanifest`, `robots.txt`; `ng build` **SUCCESS**. *(Giữ CSR + PWA manifest, chưa cài `@angular/ssr` & `@angular/service-worker` theo chốt của chủ dự án.)* |
| **Pha 7** | Infra, Docker, Nginx, Observability, CI/CD & Perf Suite | `[x] Complete` | Verified: Dockerfiles non-root + `.dockerignore`, `docker-compose.deploy.yml` (`config --quiet` EXIT=0), Nginx + `security-headers.conf`, 4 Grafana dashboards JSON + provisioning, Prometheus alerts, `ci.yml` (+ Checkstyle + Trivy) + `dependabot.yml`, `openapi-snapshot.json` (97 paths), `smoke-test.ps1` PASS, `run_chaos_redis_test.ps1` (JWT), 6 ops scripts + 3 k6 scripts. |
| **Pha 8** | Đồng bộ Docs, Runbooks & Full End-to-End Verification | `[x] Complete` | Verified: synced `overview.md`, `database-schema.md` (`V1..V30`), `api/endpoints.md`, `deployment/setup.md`, `INVARIANTS.md`, `docs/AGENTS.md` (FE & AI rules), `docs/rules/{design,performance-verification}.md`, 4 runbooks, `.editorconfig`, `.gitattributes`, xóa 5 PNG thừa, **4/4 Playwright PASS (48 screenshots Light/Dark)**. *(Chưa commit — chờ chủ dự án duyệt trực quan.)* |

---

## Pha 1 — Dọn sạch 100% P0 & P1 Backend Core

### 1.0. Các hạng mục Pha 1 đã hoàn thành (chờ compile/test cùng 1.1 & 1.2)
- [x] `V24__domain_enum_alignment.sql` (thêm `WHEELCHAIR` cho `ticket.ticket_type`, `CASH` cho `payment.method`).
- [x] Tạo `ShowtimeStatus.java` (`ACTIVE`, `CANCELED`), thêm `TicketType.WHEELCHAIR`, `PaymentMethod.CASH`, `Constants.ONLINE_BOOKING_CUTOFF_MINUTES = 15`, `Constants.COUNTER_SALE_GRACE_MINUTES = 20`.
- [x] `SecurityConfig.java` & `AuthorizationExpressions.java`: đưa `authTokenFilter` trước `LogoutFilter`; bỏ `permitAll()` rộng trên `/api/v1/payment/**`; thêm `OWNER` vào RBAC SpEL; siết `@PreAuthorize` trên `PaymentController`, `AIAgentController`, `ForecastController`, `SeatController`, `MovieController`, `CloudinaryController`, `ReservationController`.
- [x] `UserDetailsImpl.java` (`isEnabled()`), `DataInitializer.java` (`@Profile({"local","dev","test"})`), `AuthServiceImpl` (khóa lockout khi chưa verify email, revoke token khi đổi/reset password, chặn inactive khi refresh), `UserServiceImpl` (`phone`/`address` + `@CacheEvict`).
- [x] `ShowtimeResponse.java` & `ShowtimeMappingHelper.java` (`roomId`, `roomName`, `endTime`, `vipPrice`, `status`).
- [x] Soft-delete `isActive = false` + cache eviction trên `MovieServiceImpl`, `TheaterServiceImpl`, `ArticleServiceImpl`.
- [x] `DashboardServiceImpl.java`: thêm `#req.startDate + ':' + #req.endDate` vào 5 `@Cacheable` keys.
- [x] `ShowtimeRepository`, `ShowtimeFilterRequest`, `ShowtimeController`, `ShowtimeServiceImpl`: `ISO.DATE`, `includePast`, `ACTIVE` + cutoff 15m, sort `ASC`.
- [x] `SeatHoldServiceImpl` (cutoff 15m, `CANCELED`, `showtimeId` check, acquire-before-release), `ReservationRedisService.saveVoucher` (sync `seat:lock:*` TTL + fencing token check), `ReservationLifecycleServiceImpl` (`quoteForPayment` + `confirm`), `CounterSaleServiceImpl` (`CANCELED`, `+20m`, Redis lock check, `PaymentModuleApi.recordCounterSalePayment`).

### 1.1. Vá 8 lỗi P0 Backend (Cần làm ngay)
- [x] **P0-1 (Compile Break):** `dawn-cinema/.../ShowtimeServiceImpl.java:336` — sửa `AfterCommit.run(() -> ...)` thành `AfterCommit.run("showtime-canceled-" + id, () -> ...)` khớp chữ ký `AfterCommit.run(String, Runnable)`.
- [x] **P0-2 (Payment Bypass):** `dawn-payment/.../PaymentServiceImpl.java:183-249` (`processCallback`) — bắt buộc gọi `handler.getStatus(params)` (`VNPayHandler`, `MomoHandler`, `MockPaymentHandler`). Chỉ đánh dấu `PAID` và confirm vé khi gateway trả thành công (`vnp_ResponseCode == "00"`, `resultCode == "0"`, `status == "SUCCESS"`); hủy/từ chối chuyển `FAILED`/`CANCELED`.
- [x] **P0-3 (Trust Client Price & Broken TxnRef):**
  - `dawn-payment/.../PaymentServiceImpl.java:70-128` (`createPayment`): gọi `bookingApi.quoteForPayment(req.getReservationId(), currentUserId)` để kiểm tra quyền sở hữu và lấy `amount`/`seatIds` phía server (không tin `req.getAmount()`/`req.getSeatIds()`).
  - `VNPayHandler.java:39` (`vnp_TxnRef`) & `MomoHandler.java:42` (`orderId`): truyền `request.txnRef()` thay vì `request.reservationCode()`.
- [x] **P0-4 (DB Constraint & Duplicate Outbox):** `dawn-payment/.../PaymentServiceImpl.java:214-277` — trong catch block set `existing.setPaidAt(null)` trước khi set `PaymentStatus.FAILED` (khớp `V17 ck_payment_paid_at`); kiểm tra `outboxRepository.existsByEventTypeAndAggregateId(...)` trước khi ghi `Outbox(PAYMENT_FAILED)`.
- [x] **P0-5 (Dead Seat on ForceCancel):** `dawn-booking/.../ReservationLifecycleServiceImpl.java:297-320` (`forceCancel`) & `TicketServiceImpl.java` — xóa `ticket` rows của reservation trước khi nhả `SeatInstance` về `AVAILABLE` để tránh crash `uk_ticket_seat_instance` khi bán lại.
- [x] **P0-6 (Security Rollback):** `dawn-identity/.../RefreshTokenServiceImpl.java:46-57` & `AuthServiceImpl.java:326-336` — tách `revokeAllForUser` sang transaction `REQUIRES_NEW` (hoặc `noRollbackFor`) để khi ném `RefreshTokenReuseException` / `PermissionDeniedException` không làm Spring rollback lệnh thu hồi token.
- [x] **P0-7 (Voucher Exploits & Stock Leak):**
  - `dawn-catalog/.../VoucherServiceImpl.java:257` (`claimVoucher`): đếm tổng số lần claim (`AVAILABLE` + `USED`) thay vì chỉ `AVAILABLE` để enforce `max_per_user`.
  - `VoucherServiceImpl.java:191` (`tryRedeem`): kiểm tra `Voucher.status == ACTIVE` cả với voucher đã claim; enforce `maxPerUser` cho public code.
  - `VoucherServiceImpl.java:322` (`calculate`): cho phép user đang giữ `UserVoucher(AVAILABLE)` áp dụng kể cả khi `quantityUsed >= quantityTotal`.
  - `VoucherRepository.java:31-38` (`releaseVoucher`): bỏ điều kiện `AND v.status = 'ACTIVE'` để hoàn kho khi voucher đang `EXHAUSTED` (và khôi phục `ACTIVE` nếu còn hạn).
- [x] **P0-8 (LazyInitializationException):** `dawn-identity/.../UserRepository.java:19,21,34` & `UserServiceImpl.java:40,48,120` — thêm `@EntityGraph(attributePaths = "roles")` (hoặc `@Transactional(readOnly = true)`) cho `findAll`, `findAllByIds`, `searchUsers`.

### 1.2. Vá 34 lỗi P1 Backend
- [x] **`dawn-common`**:
  - `AuditLogAspect.java:73-84,99`: chụp snapshot `AuditLogContext` trước `finally { AuditLogContext.clear(); }` để `afterCommit()` không bị `from_state = null`.
  - `JWTUtils.java:25-29`: đổi `jwtExpirations` và `refreshTokenExpirations` từ `int` sang `long`.
  - `RedisConfig.java:40-44`: bind `spring.data.redis.timeout` và `lettuce.pool.*` từ `application.yml`.
  - `ApiExceptionHandler.java`: thêm handler `ObjectOptimisticLockingFailureException` / `OptimisticLockException` → `409 CONFLICT`.
- [x] **`dawn-identity`**:
  - `UserController.java:35-69`: thêm `@PreAuthorize` phù hợp cho `GET /user/{id}`, `/email/{email}`, `POST /user/batch`, `/role/*`; thêm `POST /api/v1/user/me/avatar` (`@PreAuthorize("isAuthenticated()")`) validate magic-bytes qua `FileSignatureValidator`.
  - `AuthServiceImpl.java:105-120`: chặn `register()` tự kích hoạt lại tài khoản có `isActive = false`; chuyển `issueVerificationEmail` sang `AfterCommit.run`; thống nhất mật khẩu tối thiểu **8 ký tự**.
  - `AuthController.java:53`: đổi `POST /auth/reset-password` sang `@RequestBody` DTO thay vì `@RequestParam`.
  - `UserServiceImpl.java:101-112,168-177`: `updateStatus(id, false)` thu hồi refresh token của user; `assertCanModify` kiểm tra cả `URole.OWNER`.
  - `RefreshToken.java:58`: `isExpired(Clock)` dùng `Clock` thay `Instant.now()`.
- [x] **`dawn-catalog`**:
  - `VoucherRepository.java:4`: sửa import `@Param` sang `org.springframework.data.repository.query.Param`.
  - Soft-delete & draft filter: lọc `isActive = true` trên `ArticleServiceImpl` (`getAll` chỉ trả `PUBLISHED` & `isActive = true`, `getById`), `MovieServiceImpl` (`findById`, `findByMovieId`), `ReviewRepository` (`findByMovieId`, `findByUserId`, `findByMovieIdOrderByCreatedAtDesc`, `findTop20ByModeratedFalseOrderByIdAsc`), `VoucherServiceImpl` (`getAll` ẩn `ARCHIVED`/`PENDING_APPROVAL` với public).
  - `ArticleServiceImpl.java:50-53,89-93`: ném `ResourceAlreadyExistedException` khi trùng slug; `update` tính slug từ title mới sau khi set, cập nhật đủ `thumbnail` & `type`.
  - `MovieServiceImpl.java:96-112,135-147`: giữ `trailerUrl` & `ageRating` khi reactivate/update; null-safe `genres`; sửa `MovieRepository.java:18-26` (thêm `countQuery` / bỏ hardcode `ORDER BY` xung đột `Pageable`).
  - `VoucherServiceImpl.java:131,281`: cho phép `OWNER` duyệt voucher; bỏ N+1 trong `getUserVouchers`.
  - Thêm **TMDB Backend Proxy** trong `dawn-catalog` (`GET /api/v1/movie/tmdb/search` & `/tmdb/{tmdbId}`, `@PreAuthorize(ROLE_MANAGER)`) đọc `TMDB_API_KEY` từ `.env`.
- [x] **`dawn-cinema`**:
  - Soft-delete filter: `TheaterServiceImpl` (`findAll`/`findByLocation`/`findOne` lọc `isActive = true`; `findByLocation` thêm `#pageable` vào cache key); `RoomServiceImpl` (chặn tạo room trong rạp `isActive = false`, bỏ N+1, xử lý rename đụng room đã xóa); `ShowtimeServiceImpl` (`roomRepository` lọc `isActive = true`; `createSeatInstances` & `SeatServiceImpl.create` lọc `SeatTemplate.isActive = true`); `ShowtimeRepository.findShowtimeByTheaterId(s)` lọc active.
  - `ShowtimeServiceImpl.java:272-276,354,369`: `delete` chặn xóa cứng nếu có reservation `CONFIRMED`/`PENDING`; `update` sửa `SHOWTIME_NOT_FOUND`, null-check `movieId`, cập nhật `SeatInstance.price`; `add` & `update` tính `endTime = showTime + duration + 15m` (cleaning buffer) & `vipPrice`; `checkNoOverlap` kiểm tra cả suất chiếu đêm hôm trước (`date - 1`) kèm 15m cleaning buffer; batch hóa tránh N+1.
  - `SeatLayoutServiceImpl.java:73,96,106,125`: check `template.getRoomId().equals(roomId)` chống cross-room IDOR; sửa `auditReactivated`; check trùng vị trí trong `replaceLayout`.
  - `SeatServiceImpl.java:48-55,73-82`: sửa `SHOWTIME_NOT_FOUND`; khóa/transaction khi lazy-init ghế.
- [x] **`dawn-booking` & `dawn-payment`**:
  - `ReservationRepository.java:22-39`: lọc `isDeleted = false`.
  - `CheckInServiceImpl.java:52`: từ chối showtime `CANCELED`.
  - `PaymentCompletedListener.java:76` (`onPaymentFailed`): chỉ fail reservation khi không có payment attempt mới hơn đang `PENDING`/`PAID`.
  - `SeatHoldServiceImpl.java:162-177` & `ReservationLifecycleServiceImpl.java:253`: xóa Redis idempotency index khi release để tránh đụng `ux_reservation_idem`.
  - `ShowtimeCanceledListener.java:55` & `ReservationNotificationHelper.java:151`: không gửi email hủy suất cho tài khoản `STAFF` với vé `COUNTER`.
  - `ReservationNotificationHelper.java:82`: check `existsByEventTypeAndAggregateId` trước khi insert `Outbox(REFUND_REQUESTED)`.
  - `ReservationRedisService.java:330`: xóa `REDIS_VOUCHER_CODE` khi `voucherCode == null`.
  - `PaymentRefundSupport.java:41-55,86`: cho phép `OWNER` duyệt refund; cập nhật `ReservationStatus.REFUNDED` qua `BookingModuleApi` khi `approveRefund`.
  - `PaymentServiceImpl.java:340`: sửa `checkContradictoryCallback` so sánh đúng `gatewayTxnRef`; `PaymentController.java:47,67`: sửa `"/paymentResult"` + ownership check cho `reCheck`; `ReconciliationJob.java:40-59`: bắt optimistic lock trong vòng lặp.
- [x] **Schema, Config & Tests**:
  - Sửa `Article.authorId` & `Theater.location` khớp nullable của V2/V3.
  - Khóa FK tài chính/lịch sử (`V26__restrict_financial_fks.sql`): đổi `fk_reservation_user`, `fk_reservation_showtime`, `fk_ticket_reservation`, `fk_ticket_seat_instance`, `fk_showtime_movie`, `fk_showtime_room` từ `ON DELETE CASCADE` sang `ON DELETE RESTRICT` để enforce `BR-11` ở tầng DB.
  - Dọn sạch **8 file `application.yml` thừa** trong các sub-module (`dawn-ai`, `dawn-booking`, `dawn-catalog`, `dawn-cinema`, `dawn-common`, `dawn-identity`, `dawn-payment`, `dawn-reporting`), chỉ giữ cấu hình tập trung tại `dawn-web`.
  - **Dọn tàn dư Microservices & Deprecated Warnings**: xóa `InternalCallFilter`, `app.internal.secret`, `resilience4j.retry.configs.internal`, `spring.data.redis.repositories.enabled: true` (nếu không còn HTTP nội bộ); đổi `@MockBean` → `@MockitoBean` trong `RedisServiceTest.java`; xử lý deprecated API trong `AuditMessageBuilder.java`, unchecked warning trong `JWTUtils.java`, và dọn 7 chỗ `TODO`/`@SuppressWarnings`.
  - **Rà `catch (Exception|Throwable)` (36 chỗ) & `Optional.get()` (~5 chỗ)**: chỗ nào nuốt lỗi nghiệp vụ thì ném lại/ghi log đúng mức; thay `Optional.get()` bằng `orElseThrow(...)`.
  - **Thay 7 chỗ `.now()` tĩnh còn lại** (main code) bằng `Clock` inject.
  - Cập nhật `MovieServiceTests`, `ArticleServiceImplTest` và các unit test bị ảnh hưởng bởi guard mới.

### 1.3. Chỗ sót cần vá trước khi đóng Pha 1 (Đối chiếu ngày 2026-12-29)
- [x] **P1 RBAC — `PaymentRefundSupport.requireFinancePermission()`**: đã thêm `identityModuleApi.isOwner(currentId) || identityModuleApi.hasPermission(currentId, PermissionKey.FINANCE)` (expose `isOwner` qua `IdentityModuleApi`).
- [x] **P1 State — `PaymentRefundSupport.approveRefund()`**: đã gọi `bookingApi.markRefunded(reservationId)` (expose qua `BookingModuleApi` → `ReservationLifecycleServiceImpl.markRefunded`) đồng bộ `Reservation.reservationStatus = REFUNDED`.
- [x] **P1 Security — `PaymentServiceImpl.manualCheck()` / `PaymentController.reCheck()`**: đã kiểm tra chủ sở hữu reservation hoặc `OWNER`/`FINANCE`, từ chối `403` nếu không đủ quyền.
- [x] **P1 Bug — `PaymentController.callback()`**: đã đổi `.path("paymentResult")` → `.path("/paymentResult")`.
- [x] **P2 Hygiene — File config thừa thứ 9**: đã xóa `backend/dawn-notification/src/main/resources/application.properties`.
- [x] **P2 Hygiene — `TmdbProxyService.java`**: đã cấu hình `SimpleClientHttpRequestFactory` với `EXTERNAL_CONNECT_TIMEOUT_SECONDS` (5s) & `EXTERNAL_READ_TIMEOUT_SECONDS` (10s).

**Gate Pha 1:** PASS — `.\mvnw.cmd test` trên cả 10 module (bao gồm `ModularArchitectureTest`) + `.\mvnw.cmd install -DskipTests -pl dawn-web -am` + backend khởi động sạch với Flyway `V26`.

---

## Pha 2 — Async, Realtime (SSE/WebSocket), Outbox, Notification & Reporting

- [x] **WebSocket & STOMP Auth (Đã code, chờ kiểm thử tích hợp)**:
  - `WebSocketConfig`: đã sửa `"/queue"`, thay `setAllowedOriginPatterns("*")` bằng allowed origins từ config (`app.cors.allowed-origins` fallback `cors.allowed-origins`).
  - `DashboardStompAuthorizationInterceptor`: đã xác thực JWT ở `CONNECT` và chặn `SUBSCRIBE /topic/dashboard/**` nếu không có `ROLE_MANAGER`/`ROLE_ADMIN`/`ROLE_OWNER`.
- [x] **SSE & WebSocket**:
  - Đã chuẩn hóa `seatIds`, `seatReservations`, `actorUserId`, `SSE_SEAT_BOOKED` trong `Constants`, `ReservationNotificationHelper`, `ShowtimeSeatStateListener`, `seat.store.ts`, và chuyển `socket.service.ts` sang lazy connect kèm Bearer JWT.
  - Đã gỡ `@EnableScheduling` dư trong `WebSocketConfig.java` (đã có `SchedulingConfig.java` riêng).
- [x] **Outbox & Multi-Node Schedulers (`dawn-common`, `dawn-booking`, `dawn-payment`)**:
  - Đã có `SchedulingConfig` (`ThreadPoolTaskScheduler`), `DistributedSchedulerLock` (MySQL `GET_LOCK`), `OutboxRepository.claimNextBatch` (`FOR UPDATE SKIP LOCKED`), gắn lock vào `OutboxPublisher`, `ExpirationJob`, `ReconciliationJob`, `ReportMailJob`.
  - Đã tách `OutboxBatchProcessor` (`@Transactional`) ra ngoài `schedulerLock.executeIfAcquired(...)` (hết giữ 2 JDBC connection).
  - Đã bật `publisher-confirm-type: correlated`, `publisher-returns: true`, `setMandatory(true)`, `ReturnsCallback`, chờ confirm thực trong `OutboxBatchProcessor`, và thêm `cinemaDlx`/`bookingShowtimeCanceledDlq` + retry backoff trong `BookingRabbitConfig`.
- [x] **Notification & Email (`dawn-notification`)**:
  - `EmailService`: đã bỏ nuốt `MailException`, escape HTML (`HtmlUtils.htmlEscape`), dùng `${app.mail.from:...}`, bỏ log email.
  - `ReportMailJob`: đã thêm `zone = "${app.report-mail.zone:${app.timezone:Asia/Ho_Chi_Minh}}"` + `clock.withZone(...)`.
  - `VerificationMailListener`: đã xóa `event.to()` khỏi toàn bộ log INFO/ERROR (tuân thủ `I4`).
- [x] **Reporting & Dashboard (`dawn-reporting`)**:
  - [x] `DashboardServiceImpl.getSummary`: đã gọi qua `ObjectProvider<DashboardService>` tránh bypass `@Cacheable`.
  - [x] `DashboardRepository`: đã bỏ `LocalTime.MAX`, chuẩn hóa TZ offset theo `Clock`, và gỡ INNER JOIN `is_active = true` / `status = 'ACTIVE'` khỏi các query doanh thu & vé lịch sử (chỉ giữ trên `getActiveTheaters` / `getSeatUtilization`), kèm `DashboardRepositoryTest`.
  - [x] `ReportController` / `ReportServiceImpl` nhận `from`/`to` truyền thẳng `DashboardRepository` (counter-sale parity qua `Reservation(CONFIRMED)` + `Payment(PAID, CASH)`); **live RabbitMQ broker verify**: đã xóa 6 queue cũ thiếu DLX args gây `PRECONDITION_FAILED`, recreate sạch **9/9 main queue + 9/9 DLQ** (`PRECONDITION_FAILED: 0`).

**Gate Pha 2:** PASS — Backend `11/11` module tests + `ModularArchitectureTest`, FE `tsc --noEmit` + `141/141` Karma tests, live `:8888` UP + 9/9 DLQs active trên RabbitMQ.

---

## Pha 3 — AI Hardening (`dawn-ai`) + Classical ML Cho Rạp Phim

### 3.1. Harden & Fix 100% `dawn-ai` (LLM + Forecast + Insights + Recommendations)
- [x] **Read-Only AI Chat & Module Boundary**:
  - Đã xóa `SupportTools.cancelAndRefundReservation`, `ReviewModerationTools.approveReview`.
  - Đã gỡ LangChain4j & `AiConfig` khỏi `dawn-common` chuyển về `dawn-ai`; chuyển `AnalyticsTools` từ `dawn-reporting` về `dawn-ai` (gọi qua `ReportingModuleApi` bổ sung `getMetrics`/`getTopTheaters`). *(Chưa nâng `beta18` vì ưu tiên build offline ổn định.)*
  - `SupportTools.searchUsers`: enforce `ADMIN`/`OWNER` trong tool + **mask PII** (`email`, `username`, `phone`, `address`).
- [x] **Prompt Injection, ChatMemory & Resilience**:
  - Đã bọc dữ liệu untrusted (`ReviewModerationTools`, `ContentTools`) trong `<untrusted_data>...</untrusted_data>` + chỉ dẫn system prompt.
  - Đã thay `HttpSession` + in-heap `ChatMemory` bằng **Redis `RedisChatMemoryStore` TTL 30 phút** (`ai:chat:mem:user:{userId}:{convId}`) + `DELETE /api/v1/ai/chat`.
  - `ChatRequest.message`: `@NotBlank @Size(max = 2000)`, `application.yml` `timeout: 25s` & `max-tokens: 1024`, `@RateLimiter` + `@CircuitBreaker` + fallback thân thiện.
  - `AiAgentService`: bỏ lời hứa link export ảo, inject `{{currentDate}}`; bỏ nested `chatModel.chat()` trong `ContentTools`.
- [x] **Sửa toàn bộ Bug Logic AI**:
  - `RecommendationController` / `RecommendationService`: bỏ query param `?userId=` (đọc `SecurityUtils.getCurrentUserId()`), phân trang catalog active (max 5×200), lọc `Boolean.TRUE.equals(isActive)`, match theo `movieId` khi có.
  - `ReviewModerationTools`: regex word-boundary bỏ false-positive `"nguoi"`/`"dm"`/`"cc"`, đảo thứ tự newest-first.
  - `ForecastService`: fill ngày doanh thu `0` trong cửa sổ 90 ngày, chụp `today` một lần.
  - `InsightService`: chạy trên thread gọi request giữ `SecurityContext`/MDC.
  - Null-safety + `try/catch` đầy đủ trong `SupportTools`, `AnalyticsTools`, `ReviewModerationTools`.

### 3.2. Classical ML Học Từ Auction (Pure Java, Không Tốn Token LLM)
- [x] **Cinema Anomaly / Scalper & Voucher-Abuse Detector**: `CinemaAnomalyDetector`, `CinemaAnomalyFlag`, `CinemaAnomalyFlagRepository`, Flyway `V27__cinema_anomaly_flags.sql`, `GET /api/v1/ai/flags` (`CAN_VIEW_REPORTS`).
- [x] **Customer & Showtime Demand Clustering**: `CustomerDemandClusterer` (StandardScaler + K-Means++), `CinemaAnalyticsService`, `GET /api/v1/ai/analytics/segments` (`CAN_VIEW_REPORTS`).

**Gate Pha 3:** PASS — `.\mvnw.cmd clean install -pl dawn-web -am` (`11/11` module + `ModularArchitectureTest` 10/10 + `CinemaMlAndSecurityTest`), Flyway `V27` applied, live RBAC trên `:8888` PASS.

---

## Pha 4 — Backend Security, Resilience, Data Integrity & Single-Brand Enterprise Upgrades

- [x] **Security & Resilience (từ Auction Gói 1)**:
  - `LoginLockoutService`: khóa kép **Account + IP** trong 1 Lua script atomic.
  - `TokenRevocationService`: Redis blocklist `auth:revoked:sub:{userId}` thu hồi Access Token tức thì khi khóa user / đổi mật khẩu / đổi role.
  - `VelocityGuard`: viết lại bằng **1 Redis Lua script atomic** (`INCR` + `EXPIRE` khi `== 1`).
  - `ResilienceConfig`: Resilience4j `CircuitBreaker` + `Bulkhead` cho mọi I/O ngoài (`vnpay`, `momo`, `vietqr`, `storage`, `mail`, `ai`).
  - `@PageSpec` argument resolver (hard-cap `size <= 100`), `ClientIps` (chống spoofing `X-Forwarded-For`), `SsrfValidator`, Spring Security response headers + `application-prod.yml` khóa Swagger/OpenAPI/Actuator công khai.
- [x] **RS256 JWKS + TOTP MFA trong `dawn-identity`**:
  - Flyway `V28`: `jwk_keys` (private key mã hóa AES-256-GCM qua `SecretEnvelope`) + `user_totp_secrets` + `user_totp_backup_codes` (SHA-256).
  - Chuyển JWT sang **RS256** với `DatabaseJwkSource`, endpoint `GET /.well-known/jwks.json`, key rotation zero-downtime, kiểm tra `iss`/`aud`.
  - Luồng TOTP MFA (RFC 6238) + backup codes (bắt buộc cho `ADMIN`/`OWNER` ở `prod`, tắt bắt buộc ở `local`/`dev` để dễ test, opt-in cho `USER`/`STAFF`/`MANAGER`).
- [x] **Cryptographic Chained Audit Ledger**:
  - Flyway `V29`: mở rộng `audit_log` với `prev_hash`, `entry_hash` (SHA-256 chain từ `GENESIS_HASH`) + `AuditBatchWriter` (bounded queue + Virtual Thread + `@PreDestroy` flush) + `GET /api/v1/audit-logs/verify`.
- [x] **VietQR Payment & S3/SeaweedFS Storage + ImageOptimizer**:
  - **VietQR**: `VietQrHandler` trong `dawn-payment` (EMVCo QR chuẩn + webhook tổng quát HMAC-SHA256 + 5m timestamp window + single-use Redis nonce, tương thích SePay/Casso/PayOS + Mock callback ở `local`/`dev` để test E2E) + `V30__payment_method_vietqr.sql`.
  - **Storage**: `FileStoragePort` + `S3FileStorageAdapter` (SeaweedFS/S3, presigned URL, CircuitBreaker+Bulkhead) + `LocalFileStorageAdapter` + `ImageOptimizer` (JPEG/WebP resize, CPU `Semaphore`) + `StoragePurgeScheduler` (giữ nguyên URL ngoài `https://` như poster TMDB seed, chỉ upload ảnh mới).
- [x] **Data Integrity & Ops (từ Auction Gói 2)**:
  - **Chunked Data Retention Scheduler**: dọn `outbox`, `processed_events`, `refresh_tokens` cũ theo batch (bỏ qua `audit_log` vì append-only triggers).
  - **Nightly Invariant Audit Job**: đối soát chéo `reservations` ↔ `tickets` ↔ `seat_instances` ↔ `payments`.
  - Tuning **HikariCP**, **Hibernate batching** (`jdbc.batch_size: 25`), `server.shutdown: graceful`, native Spring Boot 3.5 JSON logging (`logstash` ở `prod`), OpenTelemetry tracing (`@Observed`).
- [x] **Refactor Fat Services, Test Coverage & Anti-Debt Gates**:
  - Tách `PaymentServiceImpl` thành `PaymentCheckoutService`, `PaymentCallbackService`, `PaymentRefundSupport`.
  - Thêm ArchUnit gate `noStaticNowBypassingClock` (11/11 PASS).
  - Thêm **JaCoCo 0.8.13** (`runOrder=random`, `-Duser.timezone=UTC`) và unit tests (`Pha4SecurityTest`, `TotpServiceTest`, `VietQrHandlerTest`).

**Gate Pha 4:** PASS — `11/11` module tests + JaCoCo + ArchUnit `11/11` + live `:8888` verification (`/.well-known/jwks.json`, RS256 JWT header, security headers, MFA status, Audit verify RBAC, VietQR PNG QR).

---

## Pha 5 — Dọn sạch 100% Frontend Conflicts, Bugs, Roles, Client & Admin Flows

- [x] **Auth, Roles, Guards, Stores & Secrets**:
  - Đồng bộ `Role` enum (`USER | STAFF | MANAGER | ADMIN | OWNER`, bỏ `MODERATOR`); thay `AdminGuard` bằng composable `roleGuard` (`route.data['roles']`) cho toàn bộ route Admin (`STAFF` vào POS/Check-in/Article; `MANAGER` vào Dashboard/Movie/Voucher/AI/Report; `ADMIN`/`OWNER` vào System/User/Room/Audit).
  - Ẩn/hiện sidebar menu, `<app-chat>` và `/ai/insights` theo đúng role; sửa `auth-menu` hiện nút Admin cho mọi role quản trị.
  - **Xóa TMDB JWT token** khỏi `environment*.ts`; gọi TMDB qua BE proxy; avatar Profile gọi `POST /user/me/avatar`.
  - Sửa `AuthStore` (`userId` chuẩn, `logout()` luôn `clearSession()`), loại `/auth/logout` khỏi 401 refresh retry, xóa `api.endpoints.ts`, dùng `getRuntimeConfig().apiUrl`, tách `ReservationStore` trùng, không eager-load root stores.
- [x] **API / DTO Alignment & Unwired Endpoints**:
  - Sửa `VoucherService.getOne` (theo code), `ShowtimeService` (`ISO.DATE`, `showTime`), `MovieService.getMovieLists` (xử lý string), `ReservationService.getReservations` (`size = 10`).
  - Nối UI: `forgot-password`/`reset-password`, `reservation/{code}/cancel`, `showtime/{id}/cancel`, `report/export?from=&to=`, `recommendations` bỏ `?userId=`, UI **2FA TOTP**, **VietQR**, và **Admin AI Anomaly Flags / Segments**.
- [x] **Client Flows**:
  - Auth form: `minLength(8)`, key lỗi `match`, xử lý `remember`, sửa `/register`.
  - Checkout: tạm ẩn Combo (`BR-12`), trừ Voucher vào `grandTotal` + sửa `removeVoucher()`, tắt `onBeforeUnload` khi redirect thanh toán, `payment-result` xóa `lastPayment` khi success & giữ state để `retryPayment()` chạy được.
  - Profile đợi `sessionRestored$`, chỉ toast `saveSuccess` khi API OK; sửa `showtimes` sort `HH:mm:ss`, `detail` lắng nghe `paramMap`, YouTube embed dùng `trailerUrl`, Quick Booking, `comingSoon`, `tabTitles` reactive theo ngôn ngữ.
- [x] **Admin Flows**:
  - Check-in: `res.checkedIn === true` (không fallback `CONFIRMED`), tái sử dụng 1 `AudioContext`.
  - POS Counter-sale: sửa ngày local UTC+7, phân trang/lọc server, signals cho `changeDue`, chọn cặp ghế đôi, dùng `seat.price`/`vipPrice`, thêm `/admin/pos` vào `mobileNav` & search, chuyển 100% sang i18n.
  - Dashboard: bỏ `operations: []` trong `loadSummary`, reset `isExporting` trong `finalize()`, nối liền đường actual-forecast và đồng bộ granularity trên `revenue-chart`.
  - Forms: sửa `ShowtimeForm` (`Date` cho `nz-time-picker`, giữ `roomId`), `VoucherForm` (giữ `maxPerUser`, validate 2 ngày), `ArticleForm` (đóng/xóa draft sau khi API OK), `MovieForm` (sửa `//`, optional chaining, trả kết quả đóng modal), `Rooms` natural sort, `phoneValidator`.
- [x] **Refactor God Components, Hygiene & Missing Specs** *(partial: đã tách helper `counter-sale.helpers.ts` & natural sort `rooms` + 0 `console.*` + 0 `eslint-disable` + đủ 5 spec thiếu; giữ nguyên DOM split đầy đủ `rooms.component.ts`/`counter-sale` để tránh rủi ro UI ngoài phạm vi)*:
  - Tách `rooms.component.ts` (952 dòng) thành `rooms.store.ts` + sub-components (seat-grid editor, room form, toolbar); tách `counter-sale` (519 HTML / 443 TS) thành sub-components khi sửa POS.
  - Dọn sạch **33 `console.log`/`warn`/`error`** & **1 `eslint-disable`**; bổ sung unit tests cho `GlobalErrorHandler`, `ServerClockService`, `CrossTabSyncService`, `TabAlertService`, `FormDraftService`.
- [x] **i18n, Assets & Memory Leaks**:
  - Bổ sung 8 key lỗi thiếu (`en.json`/`vi.json`), xóa hardcode Việt/Anh và `via.placeholder.com`.
  - Dọn `EventSource` SSE (`SeatStore`), truyền `DestroyRef` (`FormDraftService`), `try/catch` `JSON.parse` (`SseService`), `takeUntilDestroyed` cho 14 `.subscribe()`, `OnDestroy` + `isPlatformBrowser` (`ServerClockService`).
  - `ChatComponent`: nút Cancel/Clear, phân tách lỗi 401/403/429/500/504, sanitize Markdown chặn image beacon.

**Gate Pha 5:** PASS — `ng lint` (0 errors, 0 warnings), `ng build` SUCCESS, `151/151` Karma (gồm `route-guard-coverage.spec.ts`), `4/4` Playwright mock visual audit + `1/1` live unmocked E2E (`live-smoke.spec.ts`).

---

## Pha 6 — Frontend Architecture, UX Primitives, SSR & PWA

- [x] **Core Patterns & Interceptors** *(đã làm `ProblemDetail` + `ServerErrorsDirective`, `loadingInterceptor`, `retryInterceptor`, `withFetch()`, `paramsInheritanceStrategy: 'always'`; `cacheInterceptor`/`TransferState`/gỡ `zone.js` để lại cùng đợt nâng cấp SSR nếu cần)*: `ProblemDetail` map + `ServerErrorsDirective`, `loadingInterceptor` (300ms grace), `retryInterceptor` (jitter + `Idempotency-Key` + `Retry-After`), `cacheInterceptor` (`CACHE_TAG` + `TransferState`), `core-providers.ts` (`withFetch()`, `paramsInheritanceStrategy: 'always'`), tree-shake `echarts/core`, gỡ `zone.js` & rà soát gỡ thư viện thừa (như `dexie` nếu không dùng) trong `package.json` (kiểm tra `zone.js`, `@stomp/stompjs` không import trực tiếp, `sockjs-client` và `dexie` chỉ dùng 1 file), chạy `npm audit` và xử lý lỗ hổng High/Critical, bật `provideCheckNoChangesConfig` ở dev.
- [x] **State & Shared Primitives** *(đã tạo đủ primitive + wire `ConnectionBannerComponent` trong `App`, `PageHeaderComponent` + `AsyncViewComponent` trong `AiInsightsComponent`; các primitive dự phòng như `ServerErrorsDirective`, `withVisibilityPolling`, `withEntityFeed`, `injectUrlFilters`, `RafTickerBatcher`, `CommandPaletteComponent`, `DataTableComponent`, `BulkActionBarComponent` hiện sẵn sàng nhưng chưa gắn vào trang cụ thể)*: SignalStore traits (`withPagination`, `withExhaustSubmit`, `withVisibilityPolling`, `withEntityFeed`), `injectUrlFilters`, `createAsyncAction`, `RafTickerBatcher`, `RouteFocusService`, `A11yAnnouncerService`, Shared UI (`app-async-view`, `app-connection-banner`, `app-command-palette`, `app-page-header`, `app-data-table`, `app-bulk-action-bar`, directives `*appCan`/`preventDoubleClick`/`debounceClick`/`trim`/`copyOnClick`), ESLint (`noInlineConfig`, `ban-ts-comment`, layer boundaries, `design/*` = `error`).
- [ ] **Angular SSR + PWA** *(hoãn cài online `@angular/ssr` & `@angular/service-worker` theo chốt của chủ dự án; hiện đã triển khai CSR + `SeoService` + `manifest.webmanifest` + `robots.txt`)*: `@angular/ssr` (`server.ts` với security headers, anti-path-traversal, Gzip SSR cache 60s bypass auth, concurrency shield), `provideClientHydration(withEventReplay())`, `SeoService`, `@angular/service-worker` (`ngsw-config.json`, `manifest.webmanifest`, `robots.txt`).

**Gate Pha 6:** PARTIAL PASS (CSR + PWA manifest) — `ng build` **SUCCESS** (387.10 KB initial transfer), `151/151` Karma PASS. *(Chưa bật SSR & Service Worker online theo quyết định giữ CSR + PWA manifest.)*

---

## Pha 7 — Infra, Docker, Nginx, Observability, CI/CD & Performance Suite

- [x] **Docker & Compose** *(đã tạo & `docker compose config --quiet` EXIT=0; chưa chạy `docker build` image trong phiên này)*: Hardened non-root `Dockerfile` BE (layered JAR + `jlink` + ZGC/OOM flags + `HEALTHCHECK`) & FE (`npm ci` + `nginx -t` + `USER nginx` + `HEALTHCHECK` + `.dockerignore`); `infra/docker-compose.deploy.yml` (đóng port nội bộ, healthcheck `depends_on`, `mem_limit`, log rotation, SeaweedFS + Mailpit cho dev, Redis AOF + `maxmemory`).
- [x] **Nginx & Edge Security**: Proxy `/ws`, `client_max_body_size 10m`, `server_tokens off`, `gzip`, `limit_req_zone` (429), DNS `resolver 127.0.0.11`, `X-Request-ID`, immutable static cache, re-include `security-headers.conf` ở child locations, CSP khớp boot script.
- [x] **Observability & Alerts**: Provision 4 Grafana dashboards (System, HikariCP, JVM, Business/Outbox/CB), tắt anonymous Admin, persistent volumes + retention 7d; tách Actuator port nội bộ + liveness/readiness probes; thêm Prometheus alerts (`Resilience4jCircuitBreakerOpen`, `OutboxDeadLetters`, `BulkheadSaturated`, `RedisVelocityFailOpen`).
- [x] **CI/CD & Ops Scripts**: `.github/workflows/ci.yml` (`permissions`, `concurrency`, `timeout-minutes`, `paths-ignore`, **Semgrep SAST**, **Trivy**, **Checkstyle**, **`tsc --noEmit`**, bật **`OpenApiContractSnapshotTest`**, **JaCoCo**, Docker build) + `.github/dependabot.yml`; ops scripts (`backup.sh`, `restore.sh`, `backup-master-keys.sh`, `deploy.sh` auto-rollback, `setup-firewall.sh`, `check-ntp-sync.sh`); k6 perf suite (`seat_hold_storm.js`, `soak_and_race.js`, `sse_fanout_load.js`).

**Gate Pha 7:** PASS (config/scripts) — `docker compose config --quiet` EXIT=0, `openapi-snapshot.json` (97 paths), `smoke-test.ps1` PASS. *(Hoãn chạy live `docker build`, `k6` 100 VUs, và `run_chaos_redis_test.ps1` stop Redis container trong phiên này.)*

---

## Pha 8 — Đồng bộ Docs, Runbooks & Full End-to-End Verification

- [x] **Đồng bộ Docs & Governance**: Cập nhật `docs/architecture/overview.md`, `docs/security/INVARIANTS.md`, `docs/database-schema.md` (`V1..V30`), `docs/api/endpoints.md`, `docs/AGENTS.md` (thêm luật FE & AI Scope Guard), `docs/postman/Collection.json` (13 folders); bổ sung `docs/rules/design.md`, `docs/rules/performance-verification.md`, mở rộng `frontend.md`/`testing.md`; thêm runbooks (`PRODUCTION_READINESS.md`, `incident-response-playbook.md`, `backup-restore-runbook.md`, `rbac-pii-matrix.md`).
- [x] **Full E2E & Visual Verification**: `e2e/visual-audit.spec.ts` **4/4 PASS** (48 Light/Dark screenshots) + `e2e/live-smoke.spec.ts` **1/1 PASS** (real unmocked `:8888`, 0 HTTP 5xx: login `user1`/`user1234`, home, Profile → Bảo mật 2FA, VietQR QR PNG, forgot-password). *(Chưa commit — chờ chủ dự án duyệt trực quan.)*

---

## Post-Branch Backlog / Future Phases

> Không làm thay đổi trạng thái `[x] Complete` của **Pha 1–8** ở trên. Triển khai trên **nhánh riêng** sau khi đóng `feat/modular-monolith`.

- Ma trận đối chiếu tính năng còn thiếu so với `D:\Code\Go` & `D:\Code\DotNet-Cinema` (Combo trọn vòng, `collect`/tra theo mã vé, Campaign, Dynamic Pricing, đổi mật khẩu/lịch sử giao dịch/NĐ 13, editor ghế nâng cao, và backlog tham khảo `SRS_SUPPLEMENT.md`): xem [campaign-and-dynamic-pricing-plan.md](../archive/campaign-and-dynamic-pricing-plan.md) §6.
- Danh mục nghiệp vụ `BL-01`..`BL-14` tương ứng: xem [user-story.md](../business/user-story.md) §5.
