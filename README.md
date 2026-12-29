# CinePlex — Cinema Ticketing & Box Office Platform

> Single-brand non-SaaS cinema ticketing, box-office POS, and operations platform built with a 10-module **Spring Boot 3.5 / Java 21 Modular Monolith** and an **Angular 20 Zoneless** frontend.

![CinePlex Modular Monolith & Booking Architecture](./docs/architecture/assets/Diagram.png)

## 1. Core Capabilities

- **3-Phase Online Booking & Realtime Seat Map**: Atomic Redis Lua seat holds (`SeatHold`), server-side `PaymentQuote` pricing, and live SSE seat-map broadcasts (`ShowtimeSseTokenStore`).
- **Box-Office POS & Gate Check-In**: Unified counter sale (tickets + combos + voucher + phone customer lookup), QR ticket check-in, and shift cashflow ledger.
- **Dynamic Pricing Engine**: Day-of-week, time-window, and holiday rules with floor guardrails (`max(35k, 50% base)`), automatic upcoming `AVAILABLE` seat sync, and 3-tier client fallback.
- **Customer Engagement**: Loyalty points-to-voucher redemption, sold-out showtime waitlist with RabbitMQ email alerts, and verified movie reviews.
- **Analytics & Read-Only AI**: Extended ECharts operations dashboard, real DB-backed K-Means customer demand clustering, anomaly detection, and strictly read-only LangChain4j AI assistant.
- **Security & Compliance**: RS256 JWKS, TOTP MFA, refresh-token rotation & revocation, SHA-256 chained `audit_log`, and Decree 13/2023/ND-CP PII anonymization.

## 2. Modular Monolith (`backend/dawn-*`)

Cross-module calls are strictly enforced by `ModularArchitectureTest` (ArchUnit) via `*ModuleApi` interfaces and `dawn-common` events—no `internal/` or `service.impl/` cross-imports.

| Module | Responsibility |
| --- | --- |
| `dawn-common` | Shared error handling, `ResponseObject`, `AfterCommit`, `ClockConfig`, Outbox, Two-Tier Cache, security/JWT/crypto utilities |
| `dawn-identity` | Auth, RS256 JWKS, Refresh Tokens, TOTP MFA, RBAC roles/permissions, account privacy anonymization |
| `dawn-catalog` | Movies (TMDB proxy), genres, campaigns, articles, vouchers, verified reviews, loyalty |
| `dawn-cinema` | Theaters, rooms, seat templates/instances, showtimes, dynamic pricing engine, waitlist |
| `dawn-booking` | 3-phase reservations, tickets, counter POS, gate check-in, combos, cashflow ledger |
| `dawn-payment` | VNPay, MoMo, EMVCo VietQR checkout & HMAC webhook verification, refund workflow |
| `dawn-notification` | SSE seat-map streaming, STOMP/WebSocket notifications, async email & waitlist listeners |
| `dawn-reporting` | Revenue KPIs, `daily_revenue_rollup`, extended dashboard analytics, scheduled report mail |
| `dawn-ai` | Read-only LangChain4j AI chat (`<untrusted_data>` + PII masking), K-Means segmentation, anomaly flags |
| `dawn-web` | Spring Boot entrypoint, OpenAPI/Swagger, Actuator, ArchUnit & integration test suite |

## 3. Tech Stack

| Layer | Technologies & Standards |
| --- | --- |
| **Backend** | Java 21 (Virtual Threads, AppCDS), Spring Boot 3.5, ArchUnit, Checkstyle, Flyway (`V1`–`V5` schema + `V100`–`V105` local seeds), `JdbcClient` + JPA |
| **Frontend** | Angular 20 (Zoneless, `OnPush`, NgRx `signalStore`), Tailwind CSS v4 + Ng-Zorro, ECharts, `ngx-translate` (`vi` / `en` 100% key parity) |
| **Data & Messaging** | MySQL `8.4.5` (InnoDB, `daily_revenue_rollup`), Redis `7` (Lua atomic hold + Two-Tier Cache + distributed locks), RabbitMQ (Transactional Outbox) |
| **Observability & Infra** | Prometheus, Grafana, Tempo, Loki/Promtail, Nginx security headers, Docker Compose, k6 load/race scripts |

## 4. Quickstart (Local)

### 1) Infrastructure (MySQL, Redis, RabbitMQ)
```powershell
Set-Location infra
Copy-Item .example.env .env   # configure local environment variables before starting
docker compose up -d
```

### 2) Backend (Spring Boot)
```powershell
Set-Location backend
.\mvnw.cmd test
.\mvnw.cmd spring-boot:run -pl dawn-web "-Dspring-boot.run.profiles=dev,local"
```

### 3) Frontend (Angular 20)
```powershell
Set-Location frontend
npm.cmd install
npm.cmd run lint
npx.cmd ng test --watch=false --browsers=ChromeHeadless
npx.cmd ng serve --port 4200
```

### Quick-Access Local URLs
- **Client Web**: `http://localhost:4200` · **Admin / POS**: `http://localhost:4200/admin`
- **Backend API**: `http://localhost:8888` · **Swagger UI**: `http://localhost:8888/api/v1/swagger-ui.html`
- **Actuator Health**: `http://localhost:8888/actuator/health`
- **Demo Accounts (`dev,local` only)**: See [docs/operations/setup.md](./docs/operations/setup.md#6-seeded-demo-accounts-devlocal-only)

## 5. Documentation Map (`docs/`)

| Document | Purpose |
| --- | --- |
| [docs/INDEX.md](./docs/INDEX.md) | Central index separating AI agent rules from system & business docs |
| [docs/ONBOARDING.md](./docs/ONBOARDING.md) | 15-minute local onboarding guide and pre-commit verification commands |
| [docs/architecture/overview.md](./docs/architecture/overview.md) | Modular Monolith architecture and 3-phase booking flow |
| [docs/architecture/database-schema.md](./docs/architecture/database-schema.md) | MySQL schema, table relationships, and canonical enum matrix |
| [docs/api/endpoints.md](./docs/api/endpoints.md) | REST API `/api/v1/*` reference, RBAC, and idempotency |
| [docs/operations/setup.md](./docs/operations/setup.md) | Environment setup, Docker Compose, Flyway seeds, and demo accounts |
| [docs/operations/runbooks.md](./docs/operations/runbooks.md) | Production readiness, incident playbook, backup/restore, and cutover runbooks |
| [docs/testing/testing-strategy.md](./docs/testing/testing-strategy.md) | Testing matrix (Unit, Testcontainers IT, k6, Chaos, Playwright) |
| [docs/security/INVARIANTS.md](./docs/security/INVARIANTS.md) | Mandatory security and SRE invariants (`I1`–`I4`) |
| [docs/security/compliance-and-rbac.md](./docs/security/compliance-and-rbac.md) | RBAC permissions matrix, Decree 13 PII policy, and audit checklist |
