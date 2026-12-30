# Identity, Compliance, Reporting & Non-Functional Requirements (`docs/business/identity-and-non-functional.md`)

> Authentication, Decree 13 personal data protection, financial reporting, read-only AI capabilities, and measurable NFRs.

## `UC-04`: Register, Verify Email, Sign In & Password Reset

- **Actor:** Guest / User.
- **Preconditions:** Valid email and password (>= 8 characters).
- **Main Flow:**
  1. User registers and verifies email via token link (with 60s resend cooldown).
  2. User signs in; system checks dual Account + IP lockout (`BR-04`), issues short-lived access token + httpOnly refresh cookie, and prompts for 2FA TOTP if enabled/enforced.
  3. Password reset invalidates active refresh/access sessions immediately (`I1`).
- **Outcome:** Authenticated session established with rotation reuse protection.
- **Exceptions:** Excessive failed logins trigger temporary lockout (`429`); unverified or locked accounts are denied.

## `UC-19`: Profile, Password Change, Transactions, 2FA & Decree 13 Privacy (`BL-05`, `BL-06`)

- **Actor:** Customer (`USER`).
- **Preconditions:** Authenticated session on `/profile`.
- **Main Flow:**
  1. Update profile info or avatar (magic-byte verified, `BR-08`), change password directly, and inspect personal payment transaction history.
  2. Enable/disable TOTP 2FA and regenerate 8 single-use backup codes.
  3. Record consent to terms version, toggle optional marketing/reminder notifications, or request **Self-Delete & Anonymize** (`BR-15`).
- **Outcome:** Account PII and historical booking/combo customer PII are wiped atomically while accounting/ledger rows stay intact (`BR-15`).
- **Exceptions:** Privileged staff/admin/owner accounts are blocked from self-deletion (`403 Forbidden`).

## `UC-14` & `UC-20`: Finance Refunds, Reporting & Read-Only AI

- **Actor:** Finance / Manager / Admin / Owner.
- **Preconditions:** Authorized role (`FINANCE`, `MANAGER`, `ADMIN`, `OWNER`).
- **Main Flow:**
  1. **`UC-14` Refunds & Reports:** Finance approves or rejects `REFUND_PENDING` requests (`BR-03`); Managers view cached dashboard KPIs (historical `daily_revenue_rollup` + live today) and export PDF/Excel reports.
  2. **`UC-20` Read-Only AI & Anomaly Review:** Managers inspect revenue forecasts, K-Means++ customer demand segments, scalper/voucher-abuse anomaly flags, and ask the **Read-Only** AI assistant operational questions.
- **Outcome:** Accurate financial reconciliation and decision support without risking automated mutations.
- **Exceptions:** AI assistant cannot mutate bookings, refunds, or reviews (`docs/agent/AGENTS.md`).

## Non-Functional Requirements (NFRs)

| Category | Target / Guarantee |
| --- | --- |
| **Seat Hold Concurrency** | Strictly `winners == 1` under concurrent Redis Lua holds (`I1`, verified at 30 threads & 500–1000 VUs) |
| **Read Latency & Scale** | Hot seat-map load uses 1 SQL JOIN (`QueryCountIT`); keyset audit pagination stays `O(1)` (`< 1 ms` at 1M rows); dashboard reads pre-aggregated `daily_revenue_rollup` |
| **Availability & Resilience** | Payment creation fails closed (`503`) if Redis is down; public catalog/seat reads fail open (`200`); multi-instance L1/L2 cache stays synchronized via Redis Pub/Sub |
| **Audit & Retention** | Append-only SHA-256 hash-chained `audit_log`; nightly chunked purge of stale ephemeral rows; 5–10 year Cold Archive blueprint (`adr-002`) |
| **Accessibility & UI** | `>= 4.5:1` contrast in Light & Dark modes, `>= 44px` mobile touch targets, zero horizontal overflow at `375px`–`1440px`, 100% `vi`/`en` i18n parity |
