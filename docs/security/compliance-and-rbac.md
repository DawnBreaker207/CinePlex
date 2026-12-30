# Security Compliance, RBAC & PII Policy (`docs/security/compliance-and-rbac.md`)

> Single-brand CinePlex role permissions matrix, personal data (PII) handling policy, and mandatory pre-merge/pre-release audit checklist mapped to [INVARIANTS.md](./INVARIANTS.md) (`I1`–`I4`).

---

## 1. RBAC Role Matrix

| Role | Admin UI Access | Key Backend Permissions | AI Chat |
| --- | --- | --- | --- |
| `USER` | None | Public catalog, own bookings/payments/profile/avatar, own MFA, self-anonymization | No |
| `STAFF` | `/admin/pos` (default landing), `/admin/checkin`, `/admin/customers` (email masked), `/admin/article` (drafts only) | Counter sale, gate check-in, masked customer lookup, article drafts (no publish/delete) | No |
| `MANAGER` | All `STAFF` + Dashboard (incl. AI Insights tab), Movie, Theater, Showtime, Reservation, Pricing, Combos, Campaigns, Voucher (create/edit only) | Reporting, TMDB proxy, catalog/showtime management, AI flags/segments, voucher submission for approval | Yes (Read-Only) |
| `ADMIN` | All `MANAGER` + User, Refund, Audit Logs, Permission, Jobs | User lock/unlock, voucher approve, refund approval, audit log verify, user search (PII masked in AI) | Yes (Read-Only) |
| `OWNER` | Full access | All `ADMIN` + permission grant/revoke, last-admin protection | Yes (Read-Only) |

---

## 2. PII Handling Policy (Decree 13/2023/ND-CP)

- Passwords, JWTs, `secretKey`, `vnp_SecureHash`, and raw TOTP secrets are never logged or returned.
- `SupportTools.searchUsers` requires `ADMIN`/`OWNER` and masks `email`, `username`, `phone`, and `address` before passing data to the LLM.
- `VerificationMailListener` never logs recipient email addresses.
- `AccountPrivacyServiceImpl` + `UserAnonymizedBookingListener` anonymize user and historical booking/combo PII on account deletion (Decree 13/2023/ND-CP) while preserving financial ledger rows.
- `audit_log` stores immutable events protected by DB append-only triggers and SHA-256 hash chaining.

---

## 3. Pre-Merge & Pre-Release Security Audit Checklist

### 3.1. RBAC & API Surface (`I1`, `I4`)
- [ ] Every mutating endpoint (`POST`/`PUT`/`PATCH`/`DELETE`) enforces `@PreAuthorize` via `AuthorizationExpressions.*` (0 literal `hasAnyRole(...)` strings).
- [ ] `SecurityGapPentestTest` (`dawn-web`) passes 100%.
- [ ] `ModularArchitectureTest` passes 100% (no `internal` package leaks across `dawn-*` modules).

### 3.2. Race Conditions, Pricing & Payments (`I1`, `I2`)
- [ ] Atomic seat holds via Redis Lua (`SeatHoldLuaRaceIT`: 30 concurrent threads yield strictly `winners == 1`).
- [ ] Payment amounts come from server-side `PaymentQuote`; client-supplied `amount` is never trusted.
- [ ] Payment callbacks/webhooks verify HMAC signatures and are idempotent; financial mutations use `@DistributedIdempotent(failClosed = true)`.
- [ ] `OutboxBatchProcessor` uses Claim-then-Publish outside DB transactions, never pinning HikariCP connections across RabbitMQ I/O.

### 3.3. Audit Ledger & Personal Data (Decree 13/2023/ND-CP)
- [ ] SHA-256 hash chain on `audit_log` is intact (`CryptographicAuditLedgerTest` passes and `GET /api/v1/audit-logs/verify` returns `valid: true`).
- [ ] Account deletion (`AccountPrivacyServiceImpl`) scrubs `users` PII and publishes `UserAnonymizedEvent` so `UserAnonymizedBookingListener` anonymizes historical `reservation` and `combo_orders` PII while preserving accounting records.
- [ ] Passwords, JWTs, secrets, and sensitive PII never appear in console or audit logs.

### 3.4. Supply Chain & Secret Hygiene
- [ ] No `.env`, private keys, or real credentials committed to Git (`git status` clean, only `infra/.example.env` tracked).
- [ ] CI pipeline `.github/workflows/ci.yml` passes Trivy scan (`CRITICAL` fail gate `exit-code: '1'`).
- [ ] Full BE (`.\mvnw.cmd test` + `-Pintegration`) and FE (`ng lint`, `ng build`, Karma) suites pass 100%.
