# CinePlex System Architecture (`docs/architecture/overview.md`)

> Overview of the 10-module Spring Boot 3.5 / Java 21 Modular Monolith, 3-phase booking flow, realtime SSE, and infrastructure topology.

## 1. High-Level Topology

**Nginx** acts as the single entry point: terminating SSL/TLS, enforcing Content-Security-Policy (CSP) and security headers (`infra/nginx/security-headers.conf`), serving Angular SPA static assets, and proxying `/api/*` and SSE connections to the Spring Boot core.

![System Architecture](./assets/Diagram.png)

*Figure 1: System interaction flow from Client through Nginx to Core Backend and Infrastructure*

> **Why Modular Monolith?** Avoids network latency and distributed-transaction orchestration overhead of microservices while preserving strict module boundaries via automated architecture tests (`ModularArchitectureTest`).

## 2. Backend Organization (10 Maven Modules)

The backend is split into 10 independent Maven modules under `com.dawn.*`. Cross-module communication is permitted **only** via `*ModuleApi` interfaces or `dawn-common` (enforced by 11 ArchUnit rules in `ModularArchitectureTest`).

| Module | Domain & Responsibilities | Key Technologies |
| --- | --- | --- |
| `dawn-web` | Bootstrapper (`@SpringBootApplication`), REST Controllers, OpenAPI, ArchUnit & IT tests | Spring Web, OpenAPI |
| `dawn-common` | Shared Kernel: exceptions, `ResponsePage`, `AuditLog`, `Outbox` (Claim-then-Publish), `AfterCommit`, `@DistributedIdempotent`, `ClockConfig`, `FileSignatureValidator` | Spring AOP, Redis, JPA |
| `dawn-identity` | Auth core: **RS256 JWKS** (`DatabaseJwkSource`, `/.well-known/jwks.json`), **TOTP MFA** (RFC 6238), Refresh Token rotation, `TokenRevocationService`, RBAC, dual Account+IP `LoginLockoutService`, Decree 13 PII anonymization | Spring Security, Redis |
| `dawn-catalog` | Movie catalog (+ TMDB Backend Proxy), `Article`, and `Voucher` (maker-checker, `@ValidTimeWindow`, `VoucherQueryService`) | Flyway, JPA |
| `dawn-cinema` | Cinema infrastructure: `Theater`, `Room`, `SeatTemplate`, `Showtime` (`ShowtimeQueryService` + commands) | Flyway, JPA |
| `dawn-booking` | **Booking Engine**: reservation lifecycle, Redis Lua soft seat hold (`SeatHoldService`), counter sale (`CounterSaleService`), reconciliation, PII listener | Redis, RabbitMQ, Outbox |
| `dawn-payment` | Payment gateways (**VNPay, MoMo, VietQR EMVCo + HMAC webhook, Mock**), callback verification, 2-step refunds (`PaymentRefundSupport`), `reservation_id` dual-write | Resilience4j, ZXing |
| `dawn-notification` | Realtime notifications (SSE `SseService` + `SseHeartbeatJob` 20s, STOMP auth, `ShowtimeSseTokenStore`) and confirmation emails | SSE, WebSocket, JavaMail |
| `dawn-reporting` | Dashboard analytics (`JdbcClient` + Virtual Threads + `daily_revenue_rollup`) and PDF/Excel report exports | RabbitMQ, JasperReports |
| `dawn-ai` | **Read-Only** chatbot (Redis `ChatMemoryStore`, `<untrusted_data>`, PII mask), forecasting & Classical ML (`CinemaAnomalyDetector`, `CustomerDemandClusterer`) | LangChain4j |

## 3. Realtime Sync & 3-Phase Booking Flow

### 3.1. Realtime Seat Sync (Redis + SSE)
- **Redis Soft Hold**: Selecting seats acquires an atomic Redis Lua lock with a 15-minute TTL (business rule `BR-01`; state transitions in [state-machine.md](./state-machine.md)).
- **SSE Heartbeat & Watchdog**: Seat state changes (`HOLD` / `RELEASE` / `BOOKED`) broadcast over SSE (`/api/v1/notification/subscribe/showtime/**`). The backend emits heartbeats every **20 seconds** (`SseHeartbeatJob`) and the frontend `ZombieSocketWatchdog` (**45 seconds**) reconnects silently on stalled streams.

### 3.2. 3-Phase Booking Flow
1. **Phase 1 — Initialize Reservation (`INIT`)**: Create a draft `Reservation` with a unique `reservationCode` to track booking intent before locking seats.
2. **Phase 2 — Soft Seat Hold (`HOLD` in Redis)**: Lock seats atomically in Redis with `VelocityGuard`, avoiding database write bloat on abandoned checkouts.
3. **Phase 3 — Payment & Confirmation (`PAID` / `CONFIRMED`)**:
   - Payment URL creation (`POST /api/v1/payment/create`) is guarded by `@DistributedIdempotent(failClosed = true)` (invariant `I2` — returns `409 CONFLICT` on duplicates, `503 SERVICE_UNAVAILABLE` if Redis is down).
   - On gateway callback confirmation, the system commits tickets and payment to MySQL, releases Redis locks, writes an **Outbox** record (processed outside DB transactions via Claim-then-Publish), and triggers async RabbitMQ workers (PDF tickets, email) via `AfterCommit.run(...)`.

## 4. Frontend & State Management

The frontend is built with **Angular 20 (Zoneless Change Detection)** organized by **Domain-Driven Design** (`core/`, `domain/`, `features/`, `layout/`, `shared/`):

- **State Management**: 100% **`@ngrx/signals` (`signalStore`)** with `withCallState()` (`core/stores/call-state.feature.ts`); NgRx Classic Store has been completely removed.
- **Resilience & UX**: Client-server clock sync via `ServerClockService`, silent background requests via `HTTP_CONTEXT.silent()`, and leak prevention via `takeUntilDestroyed`.
- **Runtime Config**: Resolves API URLs dynamically at boot from `/assets/config.json` (`loadRuntimeConfig()`) rather than hardcoding at build time.

## 5. Infrastructure & Observability

- **Containerization**: Orchestrated via `infra/docker-compose.yml` (App, MySQL, Redis, RabbitMQ, Nginx), `infra/docker-compose.scale.yml` (ProxySQL + multi-replica), and `infra/docker-compose.monitor.yml`.
- **Database Migration**: Schema managed by Flyway (`db/migration/schema/V1..V5`); local demo seeds live separately in `db/seed/` (`V100..V105`) and load only under the `local` profile.
- **Observability & SRE**: Prometheus (with alert rules in `infra/prometheus/alerts.yml`), Grafana, Tempo (distributed tracing), Loki + Promtail (log aggregation).
- **Media CDN**: Movie posters and article thumbnails are stored on Cloudinary; the database stores URLs only after magic-byte validation via `FileSignatureValidator`.

## 6. Package & Folder Grouping Standard

CinePlex follows a **Hybrid Grouping Standard** combining clear module boundaries with pragmatic folder sizing (Rule of Three — avoid 1–2 file micro-folders):

- **Backend (Hybrid Modular Monolith):**
  - **Level 1 — Maven Module per Bounded Context:** `dawn-*` modules communicate exclusively via `*ModuleApi` interfaces or `dawn-common` (enforced by `ModularArchitectureTest`).
  - **Level 2 — Package-by-Layer (default for `<= ~60` files):** `api/`, `internal/`, `controller/`, `service/`, `service/impl/`, `repository/`, `model/`, `dto/{request,response}/`, `config/`, `policy/`, `helper/`. Keep single-file constants, exceptions, and configs flat inside their parent layer rather than creating 1-file sub-packages.
  - **Level 3 — Vertical Sub-Feature Slice:** Extract a dedicated sub-package (e.g., `com.dawn.booking.combo.*`) only when a module grows beyond ~60 files and contains a distinct aggregate with `>= 4–5` cohesive files across layers.
- **Frontend (Feature-Sliced Angular 20):**
  - `core/`: application-wide singletons (`auth/`, `config/`, `guards/`, `interceptors/`, `stores/`, and 5 semantic `core/services/` groups: `realtime/`, `browser/`, `ui/`, `error/`, `io/`).
  - `domain/<entity>/{data-access,models}/`: stateless HTTP services, SignalStores, and domain/DTO models.
  - `features/{client,admin,auth}/<feature>/`: routed page components at the feature root + `components/` for extracted modals/sub-views (keeping components `<= ~150` lines TS).
  - `shared/{components,directives,pipes,utils}/`: reusable presentation primitives with zero business logic.
