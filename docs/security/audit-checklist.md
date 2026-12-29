# Security & Release Audit Checklist (`docs/security/audit-checklist.md`)

> Mandatory pre-merge and pre-release security checklist mapped to [INVARIANTS.md](./INVARIANTS.md) (`I1`–`I4`) and [rbac-pii-matrix.md](./rbac-pii-matrix.md).

## 1. RBAC & API Surface (`I1`, `I4`)

- [ ] Every mutating endpoint (`POST`/`PUT`/`PATCH`/`DELETE`) enforces `@PreAuthorize` via `AuthorizationExpressions.*` (0 literal `hasAnyRole(...)` strings).
- [ ] `SecurityGapPentestTest` (`dawn-web`) passes 100%.
- [ ] `ModularArchitectureTest` passes 100% (no `internal` package leaks across `dawn-*` modules).

## 2. Race Conditions, Pricing & Payments (`I1`, `I2`)

- [ ] Atomic seat holds via Redis Lua (`SeatHoldLuaRaceIT`: 30 concurrent threads yield strictly `winners == 1`).
- [ ] Payment amounts come from server-side `PaymentQuote`; client-supplied `amount` is never trusted.
- [ ] Payment callbacks/webhooks verify HMAC signatures and are idempotent; financial mutations use `@DistributedIdempotent(failClosed = true)`.
- [ ] `OutboxBatchProcessor` uses Claim-then-Publish outside DB transactions, never pinning HikariCP connections across RabbitMQ I/O.

## 3. Audit Ledger & Personal Data (Decree 13/2023/ND-CP)

- [ ] SHA-256 hash chain on `audit_log` is intact (`CryptographicAuditLedgerTest` passes and `GET /api/v1/audit-logs/verify` returns `valid: true`).
- [ ] Account deletion (`AccountPrivacyServiceImpl`) scrubs `users` PII and publishes `UserAnonymizedEvent` so `UserAnonymizedBookingListener` anonymizes historical `reservation` and `combo_orders` PII while preserving accounting records.
- [ ] Passwords, JWTs, secrets, and sensitive PII never appear in console or audit logs.

## 4. Supply Chain & Secret Hygiene

- [ ] No `.env`, private keys, or real credentials committed to Git (`git status` clean, only `infra/.example.env` tracked).
- [ ] CI pipeline `.github/workflows/ci.yml` passes Trivy scan (`CRITICAL` fail gate `exit-code: '1'`).
- [ ] Full BE (`.\mvnw.cmd test` + `-Pintegration`) and FE (`ng lint`, `ng build`, Karma) suites pass 100%.
