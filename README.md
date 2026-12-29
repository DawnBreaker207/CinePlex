# CinePlex — Cinema Ticketing & Box Office Platform

> Single-brand non-SaaS cinema ticketing and box-office platform built with a 10-module Spring Boot 3.5 / Java 21 Modular Monolith and Angular 20 Zoneless frontend.

## 1. Architecture & Core Stack

| Layer | Technologies & Standards |
| --- | --- |
| **Backend** | Java 21 (Virtual Threads, AppCDS), Spring Boot 3.5, ArchUnit (`*ModuleApi` ↔ `internal`), Flyway (`V1`–`V18`), `JdbcClient` + JPA |
| **Frontend** | Angular 20 (Zoneless, `OnPush`, SignalStore), Tailwind CSS v4 + Ng-Zorro, `ngx-translate` (`vi` / `en` 100% key parity) |
| **Data & Messaging** | MySQL `8.4.5` (InnoDB, `daily_revenue_rollup`, partition-ready `audit_log`), Redis `7` (Lua atomic seat hold + Two-Tier Cache Pub/Sub + distributed lock), RabbitMQ (Transactional Outbox Claim-then-Publish) |
| **Payments & Realtime** | VietQR / VNPAY / MoMo (server-side quote + HMAC/signature verification), SSE seat-map broadcast (`ShowtimeSseTokenStore`) |
| **Security & Compliance** | JWT + Refresh Token rotation & revocation, RBAC `AuthorizationExpressions`, Cryptographic SHA-256 Audit Ledger, Decree 13/2023/ND-CP PII scrubbing |

## 2. Quickstart (Local)

### Infrastructure (MySQL, Redis, RabbitMQ)
```powershell
Set-Location D:\Code\CinePlex\infra
Copy-Item .example.env .env   # configure local environment variables before starting
docker compose up -d
```

### Backend (Spring Boot)
```powershell
Set-Location D:\Code\CinePlex\backend
.\mvnw.cmd test
.\mvnw.cmd spring-boot:run -pl dawn-web "-Dspring-boot.run.profiles=dev,local"
```

### Frontend (Angular 20)
```powershell
Set-Location D:\Code\CinePlex\frontend
npm.cmd install
npm.cmd run lint
npx.cmd ng test --watch=false --browsers=ChromeHeadless
npx.cmd ng serve --port 4200
```

## 3. Documentation Map (`docs/`)

| Document | Purpose |
| --- | --- |
| [docs/INDEX.md](./docs/INDEX.md) | Central index for all project documentation |
| [docs/ONBOARDING.md](./docs/ONBOARDING.md) | 15-minute onboarding guide and quick verification commands |
| [docs/architecture/overview.md](./docs/architecture/overview.md) | Modular Monolith architecture and 3-phase booking flow |
| [docs/architecture/database-schema.md](./docs/architecture/database-schema.md) | MySQL schema, table relationships, and canonical enums |
| [docs/operations/setup.md](./docs/operations/setup.md) | Environment setup, Docker Compose, Flyway seeds, and operational scripts |
| [docs/testing/testing-strategy.md](./docs/testing/testing-strategy.md) | Testing matrix (Unit, Testcontainers IT, k6, Chaos, Playwright) |
| [docs/security/INVARIANTS.md](./docs/security/INVARIANTS.md) | Mandatory security and SRE invariants (`I1`–`I4`) |
