# CinePlex

**Single-brand cinema ticketing, box-office POS, and operations platform** built on a 10-module Java 21 / Spring Boot 3.5 Modular Monolith and an Angular 20 Zoneless frontend.

[![CI](https://github.com/DawnBreaker207/CinePlex/actions/workflows/ci.yml/badge.svg)](https://github.com/DawnBreaker207/CinePlex/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot 3.5.3](https://img.shields.io/badge/Spring%20Boot-3.5.3-brightgreen)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](./LICENSE)

**Status:** Actively maintained (`v1.0.0` on `main` / `develop`) · **License:** [MIT](./LICENSE)

> [!NOTE]
> **Why a Modular Monolith instead of microservices or a flat CRUD app?**
> CinePlex keeps all 10 `dawn-*` domains in one deployable JAR with **ArchUnit-enforced module boundaries** (`*ModuleApi` + `dawn-common` events) so cross-module calls stay local and refactorable without distributed-transaction overhead, while hot paths still isolate contention via **Redis Lua atomic seat holds**, **Transactional Outbox** (RabbitMQ), and **`JdbcClient` + `daily_revenue_rollup`**.

**Deliberate Scope (Non-Goals):** CinePlex is **Single-Brand B2C + B2E** only. Multi-tenant SaaS isolation, separate OAuth2 authorization servers, and mutating AI actions are intentionally excluded ([master-plan.md](./docs/architecture/master-plan.md)).

---

## Interface Preview

| Client Booking Home | Admin Revenue & ECharts Dashboard | Box-Office POS & Check-In |
| --- | --- | --- |
| ![CinePlex client booking homepage with featured movie hero and showtime quick-finder](./docs/assets/client-home.png) | ![CinePlex admin dashboard with revenue KPI cards and ECharts payment/revenue analytics](./docs/assets/admin-dashboard.png) | ![CinePlex box-office POS workspace with showtimes, combo, check-in, and shift ledger tabs](./docs/assets/admin-pos.png) |

---

## Quickstart (Local)

### Prerequisites
- **Java 21** (Temurin/JDK 21; Maven Wrapper `./mvnw` / `.\mvnw.cmd` included)
- **Node.js 20+** & **npm**
- **Docker & Docker Compose** (MySQL `8.4.5`, Redis `7`, RabbitMQ)

### 1. Start Infrastructure
```powershell
Set-Location infra
Copy-Item .example.env .env   # review ports/credentials before starting
docker compose up -d
```

### 2. Run Backend (`:8888`)
```powershell
Set-Location backend
Copy-Item .env.example .env   # fill in local DB/Redis/RabbitMQ/JWT values
.\mvnw.cmd test -q
.\mvnw.cmd spring-boot:run -pl dawn-web "-Dspring-boot.run.profiles=dev,local"
```

Verify the backend is healthy and dynamic pricing rules are active:
```powershell
Invoke-RestMethod http://localhost:8888/actuator/health
# Expected: @{ status = "UP" }
```

### 3. Run Frontend (`:4200`)
```powershell
Set-Location frontend
npm.cmd install
npm.cmd run lint
npx.cmd ng serve --port 4200
```

- **Client Web:** `http://localhost:4200` · **Admin / POS:** `http://localhost:4200/admin`
- **Swagger UI:** `http://localhost:8888/api/v1/swagger-ui.html`
- **Demo Accounts (`dev,local` only):** See [docs/operations/setup.md](./docs/operations/setup.md#6-seeded-demo-accounts-devlocal-only)

---

## Architecture & Core Capabilities

![CinePlex 10-Module Modular Monolith & 3-Phase Booking Architecture](./docs/architecture/assets/Diagram.png)

- **3-Phase Booking & Realtime Seat Map:** Redis Lua atomic seat holds (`SeatHold`), server-side `PaymentQuote` pricing, and live SSE seat-map broadcasts (`ShowtimeSseTokenStore`).
- **Box-Office POS & Check-In:** Unified counter sale (tickets + combos + voucher + phone customer lookup), QR ticket check-in, and shift cashflow ledger.
- **Dynamic Pricing Engine:** Day-of-week, time-window, and holiday rules with floor guardrails (`max(35k, 50% base)`), automatic upcoming `AVAILABLE` seat sync, and 3-tier client fallback.
- **Customer Engagement:** Loyalty points-to-voucher redemption, sold-out showtime waitlist with RabbitMQ email alerts, and verified movie reviews.
- **Analytics & Read-Only AI:** Extended ECharts dashboard, DB-backed K-Means customer demand clustering, anomaly detection, and strictly read-only LangChain4j AI chat.

<details>
<summary><strong>10-Module Backend Map (backend/dawn-*)</strong> — enforced by ModularArchitectureTest</summary>

| Module | Responsibility |
| --- | --- |
| `dawn-common` | Shared error handling, `ResponseObject`, `AfterCommit`, `ClockConfig`, Outbox, Two-Tier Cache, crypto/JWT utilities |
| `dawn-identity` | Auth, RS256 JWKS, Refresh Tokens, TOTP MFA, RBAC roles/permissions, Decree 13 account anonymization |
| `dawn-catalog` | Movies (TMDB proxy), genres, campaigns, articles, vouchers, verified reviews, loyalty |
| `dawn-cinema` | Theaters, rooms, seat templates/instances, showtimes, dynamic pricing engine, waitlist |
| `dawn-booking` | 3-phase reservations, tickets, counter POS, gate check-in, combos, cashflow ledger |
| `dawn-payment` | VNPay, MoMo, EMVCo VietQR checkout & HMAC webhook verification, refund workflow |
| `dawn-notification` | SSE seat-map streaming, STOMP/WebSocket notifications, async email & waitlist listeners |
| `dawn-reporting` | Revenue KPIs, `daily_revenue_rollup`, extended dashboard analytics, scheduled report mail |
| `dawn-ai` | Read-only LangChain4j AI chat (`<untrusted_data>` + PII masking), K-Means segmentation, anomaly flags |
| `dawn-web` | Spring Boot entrypoint, OpenAPI/Swagger, Actuator, ArchUnit & integration test suite |

</details>

---

## Security & Data Posture

- **Auth & Ledger:** RS256 JWKS (`/.well-known/jwks.json`), TOTP MFA, refresh-token rotation & revocation, and SHA-256 hash-chained `audit_log`.
- **RBAC & Privacy:** `AuthorizationExpressions` across `USER | STAFF | MANAGER | ADMIN | OWNER` and Decree 13/2023/ND-CP PII anonymization.
- **Migrations & Seeds:** Flyway schema `V1`–`V5` (`validate-on-migrate: true`); demo seeds `V100`–`V105` load strictly under the `local` profile.

---

## Documentation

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
| [docs/agent/rules/workflow.md](./docs/agent/rules/workflow.md) | 2-branch Git Flow (`main` + `develop`), PR rules, and release strategy |
