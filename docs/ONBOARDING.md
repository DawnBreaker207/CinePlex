# CinePlex — 15-Minute Onboarding (`docs/ONBOARDING.md`)

> Quick-start guide for setting up the local development environment; see [setup.md](./operations/setup.md) for full deployment and environment variable details.

## 1. Recommended Reading Order Before Coding

1. [AGENTS.md](../AGENTS.md) & [docs/agent/AGENTS.md](./agent/AGENTS.md) — Active stack and mandatory workspace rules.
2. [overview.md](./architecture/overview.md) — 10-module Modular Monolith architecture and 3-phase booking flow.
3. [INVARIANTS.md](./security/INVARIANTS.md) — Security and SRE invariants (`I1`–`I4`).
4. [INDEX.md](./INDEX.md) — Complete documentation index.

## 2. Prerequisites

- **Java 21** (JDK 21+) & Maven Wrapper (`backend\mvnw.cmd`).
- **Node.js 20+** & npm (`npm.cmd` on Windows PowerShell).
- **Docker Desktop** (MySQL `8.4.5`, Redis `7`, RabbitMQ).

## 3. Run Locally in 4 Steps

### Step 1 — Start Infrastructure (MySQL, Redis, RabbitMQ)
```powershell
Set-Location infra
Copy-Item .example.env .env   # fill local values before starting
docker compose up -d
```

### Step 2 — Run Backend (`:8888`)
```powershell
Set-Location backend
.\mvnw.cmd install -DskipTests
Set-Location backend\dawn-web
java -jar target\dawn-web-0.0.1-SNAPSHOT.jar --spring.profiles.active=dev,local --server.port=8888
```
> The `dev,local` profile enables Flyway schema migrations (`V1`–`V18`) and demo seeds (`db/seed/V100`–`V101`).

### Step 3 — Run Frontend (`:4200`)
```powershell
Set-Location frontend
npm.cmd install
npx.cmd ng serve --port 4200
```

### Step 4 — Verify Login & Demo Accounts
See seeded demo accounts and local URLs in [setup.md](./operations/setup.md#6-seeded-demo-accounts-devlocal-only).

## 4. Verification Commands Before Committing

| Scope | Command |
| --- | --- |
| **BE Unit & ArchUnit** | `Set-Location backend; .\mvnw.cmd test` |
| **BE Integration (Testcontainers)** | `Set-Location backend; .\mvnw.cmd test-compile failsafe:integration-test failsafe:verify -Pintegration -pl dawn-web` |
| **FE Lint + Build + Karma** | `Set-Location frontend; npm.cmd run lint; npm.cmd run build; npx.cmd ng test --watch=false --browsers=ChromeHeadless` |
