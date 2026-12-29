# CinePlex Master Plan (`docs/architecture/master-plan.md`)

> Single-Brand Non-SaaS 8-phase standardization and upgrade roadmap, agent handoff protocol, and verification gates.

## 0. Agent Handoff & Execution Protocol

### 0.1. Mandatory Reading Order Before Editing Code
1. `docs/architecture/overview.md` — 10-module Modular Monolith (`dawn-*`) & 3-phase booking flow.
2. `docs/agent/AGENTS.md` — Mandatory rules table and task-specific rule files (`docs/agent/rules/`).
3. `docs/security/INVARIANTS.md` — Security and SRE invariants (`I1`–`I4`).
4. `docs/architecture/master-plan.md` (this file) — Progress tracker and active phase gates.

### 0.2. Multi-Agent Handoff Rules
- **Check the Progress Tracker** below before starting; **never** begin Phase `N+1` until Phase `N` gates pass 100%.
- **Update status immediately**: mark `[ ]` -> `[x]` for each item and gate in this file.
- **Windows PowerShell 5.1**: never use `&&` or `||` (use `;` and check `$LASTEXITCODE`).
- **Backend Build**: always run `.\mvnw.cmd install -DskipTests -pl <module>,dawn-web -am` (after stopping any running backend daemon); never rely on stale `.m2` snapshots.
- **Respect ArchUnit (`ModularArchitectureTest`)**: cross-module calls only via `*ModuleApi`, `@Scheduled` only in `*Job`/`*Scheduler`/`*Publisher`, no `@Transactional`/Repository in Controllers, post-commit side effects via `AfterCommit.run(description, action)`.

### 0.3. Non-SaaS Scope Exclusions
CinePlex is a **Single-Brand B2C + B2E** cinema platform. Do **NOT** implement SaaS/Multi-tenant features:
- `TenantContext`, `TenantIsolated`, `TenantIsolationAspect`, `OrgFeature`, `OrgApiKey`, `ApiKeyAuthFilter`.
- Enterprise SSO / `verified_domains` / `DynamicOidcClientRegistrationRepository` / JIT Provisioning.
- Tenant Billing / Subscriptions (`BillingService`, `BillingPlan`, `BillingInvoice`).
- Tenant Outbound Webhooks (`WebhookEndpoint`, `WebhookDelivery`).
- Separate `auth-server` microservice (Spring Authorization Server).
- Kotlin Multiplatform mobile (`mobile/`).
- Renaming `dawn-*` packages to `cineplex-*` (high churn, low value).

### 0.4. Global Settled Decisions

| Topic | Settled Decision | Reference |
| --- | --- | --- |
| Architecture | Keep **Modular Monolith** (`dawn-*`), Single-Brand Cinema | `docs/architecture/overview.md` |
| AI Chat (`dawn-ai`) | **Strictly Read-Only** — lookup, analytics, drafting only; all mutating tools removed | Phase 3 |
| Auth & Crypto | **RS256 JWKS + TOTP MFA (2FA)** inside `dawn-identity` (enforced for `ADMIN`/`OWNER` in `prod`, optional in `local`/`dev` and for `USER`/`STAFF`/`MANAGER`) | Phase 4 |
| Audit Integrity | **Cryptographic Chained Audit Ledger (SHA-256)** preventing tampering with financial logs | Phase 4 |
| Payments | **EMVCo VietQR** + HMAC-SHA256 webhook (5m window + Redis nonce) + Mock callback in `local`/`dev` alongside VNPay & MoMo; counter sales default to `CASH` | Phase 1, Phase 4 |
| Storage & Media | `FileStoragePort` + **S3/SeaweedFS** + `ImageOptimizer` (WebP); keep external `https://` seed URLs, upload new user/admin media to S3/SeaweedFS | Phase 4 |
| Frontend Platform | **Angular 20 Zoneless + PWA manifest** (`ngsw-config.json` / SSR deferred) | Phase 5, Phase 6 |
| Password Policy | Minimum **8 characters** across BE + FE (preserving demo seed `user1234`) | Phase 1, Phase 5 |
| TMDB & Avatar | TMDB search via **Backend Proxy** (no token in FE); user avatar upload via `POST /api/v1/user/me/avatar` | Phase 1, Phase 5 |
| Booking Rules | Online cutoff **15m** (`BR-09`); counter sale grace **+20m** (`BR-10`); `endTime = showTime + duration + 15m` cleaning buffer; soft-delete (`BR-11`); end-to-end server-side combos (`BR-12`) | [rules.md](../business/rules.md) |

## 1. Progress Tracker

| Phase | Name | Status | Handoff Summary |
| --- | --- | --- | --- |
| **Phase 1** | Backend Core P0 & P1 Stabilization | `[x] Complete` | All P0/P1 fixes and §1.3 items verified (`PaymentRefundSupport` OWNER + `markRefunded`, `manualCheck` ownership, `/paymentResult`, removed redundant `application.properties`, `TmdbProxyService` timeouts). |
| **Phase 2** | Async, Realtime (SSE/WS), Outbox, Notification & Reporting | `[x] Complete` | Verified live: 9/9 RabbitMQ queues + 9/9 DLQs (`PRECONDITION_FAILED: 0`), `OutboxBatchProcessor` + publisher confirms, `DistributedSchedulerLock`, STOMP auth, `EmailService` + `VerificationMailListener` (no PII), `ReportMailJob` TZ, `DashboardRepository` historical revenue parity, `SSE_SEAT_BOOKED`/`SEAT_RELEASE` + `seat.store.ts` + lazy `socket.service.ts`. |
| **Phase 3** | AI Hardening (`dawn-ai`) + Classical ML | `[x] Complete` | Verified live: LangChain4j isolated in `dawn-ai`, `AnalyticsTools` via `ReportingModuleApi`, Read-Only AI Chat + `<untrusted_data>` + PII mask + Redis `ChatMemoryStore` (30m TTL) + CircuitBreaker/RateLimiter, IDOR `/recommendations` closed, anomaly flags schema (`V7`) applied, `CinemaAnomalyDetector` + `CustomerDemandClusterer`, `11/11` module tests + live RBAC PASS. |
| **Phase 4** | BE Security, Resilience, Data Integrity & Enterprise Upgrades | `[x] Complete` | Verified: consolidated Flyway schema `V1`–`V18` (`V18` 100M redesign), RS256 JWKS, TOTP MFA, SHA-256 Audit Chain, VietQR, `FileStoragePort`, `TwoTierCache` (Caffeine L1 + Redis L2), Retention/Invariant jobs, `WebConfig` (`/api-docs` `200`, 97 paths), Checkstyle 0 violations (`11/11`), ArchUnit `11/11`, JaCoCo 0.8.13, `SeatHoldLuaRaceIT` PASS. |
| **Phase 5** | Frontend Conflicts, Bugs, Roles, Client & Admin Flows | `[x] Complete` | Verified: `roleGuard`, `/admin/ai-insights`, `mfa-settings`, `vietqr-checkout`, `forgot-password`, `reset-password`, `cancelReservation`/`cancelShowtime`, `AuthStore`, `AuthInterceptor`, `Chat`, `CheckIn`, `CounterSale` (+ `PosTicketsTabComponent`), `Rooms` (+ helpers), `Dashboard`, **0 `console.*`**, **0 `eslint-disable`**, **0 ESLint errors/warnings**, **167/167 Karma**, **4/4 Playwright visual audit PASS**. |
| **Phase 6** | Frontend Architecture, UX Primitives & PWA | `[x] Complete` | Verified: interceptors (`loading`/`retry`/`cache`), `SeoService`, `A11yAnnouncer`, `RouteFocus`, SignalStore traits (`withPagination`, `withExhaustSubmit`, `withVisibilityPolling`, `withEntityFeed`), `injectUrlFilters`, `RafTickerBatcher`, `ProblemDetail` + `ServerErrorsDirective`, shared UI primitives, `withFetch()`, `manifest.webmanifest`, `robots.txt`; `ng build` **SUCCESS**. *(CSR + PWA manifest kept; `@angular/ssr` & `@angular/service-worker` deferred.)* |
| **Phase 7** | Infra, Docker, Nginx, Observability, CI/CD & Perf Suite | `[x] Complete` | Verified: non-root Dockerfiles (Java 21 AppCDS `app.jsa`) + `.dockerignore`, `docker-compose.deploy.yml` & `docker-compose.scale.yml` (`ProxySQL`), Nginx + `security-headers.conf`, 4 Grafana dashboards + Prometheus alerts, `ci.yml` (Checkstyle, `-Pintegration`, Trivy `CRITICAL` gate) + `dependabot.yml`, `openapi-snapshot.json`, `smoke-test.sh` PASS, `chaos-redis-drill.sh`, ops & k6 scripts. |
| **Phase 8** | Docs Sync, Runbooks & End-to-End Verification | `[x] Complete` | Verified: synced `overview.md`, `database-schema.md`, `api/endpoints.md`, `setup.md`, `INVARIANTS.md`, `docs/agent/AGENTS.md`, `docs/agent/rules/*`, runbooks, ADRs (`adr-001`, `adr-002`), `ONBOARDING.md`, `dev-accounts.md`, `migration-cutover-runbook.md`, `audit-checklist.md`. |

## 2. Post-Branch Follow-ups

- Squashed Flyway schema migrations to `V1`–`V5` (+ `V100`–`V105` local seeds) and implemented `BL-08` (Loyalty -> Personal Voucher), `BL-11` (Sold-Out Waitlist + RabbitMQ email), `BL-13` (Cashflow Ledger & Shift Close), atomic counter sale (Tickets + Combos + Voucher + Phone Search), force-majeure-only showtime cancellation (`CancelShowtimeRequest`), Verified Movie Reviews (`GET /api/v1/movies/*/reviews`), End-to-End Dynamic Pricing (`GET /api/v1/pricing/matrix`, floor guardrail `max(35k, 50% base)`, live upcoming `AVAILABLE` seat sync, 3-tier Client `/pricing` fallback), Extended Dashboard (`GET /api/v1/dashboard/extended` + 7 ECharts), and real DB-backed K-Means segmentation in AI Insights.
- Adopted strict coding, hygiene, and backlog rules in `docs/agent/` and tracked compliance findings in [BACKLOG.md](../BACKLOG.md).
- Deferred backlog (`BL-09`, `BL-10`, `BL-14`): tracked in [README.md](../business/README.md) §5.
- Production follow-up after sustained dual-write verification: `V6` contract migration adding `NOT NULL` + `FK fk_payment_reservation` on `payment.reservation_id`, and monthly `RANGE COLUMNS (created_at)` partitioning once `audit_log` > 10M or `seat_instance` > 20M rows.
