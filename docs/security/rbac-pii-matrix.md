# RBAC & PII Matrix (`docs/security/rbac-pii-matrix.md`)

> Single-brand CinePlex role permissions matrix and personal data (PII) handling policy.

| Role | Admin UI Access | Key Backend Permissions | AI Chat |
| --- | --- | --- | --- |
| `USER` | None | Public catalog, own bookings/payments/profile/avatar, own MFA, self-anonymization | No |
| `STAFF` | `/admin/pos` (default landing), `/admin/checkin`, `/admin/customers` (email masked), `/admin/article` (drafts only) | Counter sale, gate check-in, masked customer lookup, article drafts (no publish/delete) | No |
| `MANAGER` | All `STAFF` + Dashboard (incl. AI Insights tab), Movie, Theater, Showtime, Reservation, Pricing, Combos, Campaigns, Voucher (create/edit only) | Reporting, TMDB proxy, catalog/showtime management, AI flags/segments, voucher submission for approval | Yes (Read-Only) |
| `ADMIN` | All `MANAGER` + User, Refund, Audit Logs, Permission, Jobs | User lock/unlock, voucher approve, refund approval, audit log verify, user search (PII masked in AI) | Yes (Read-Only) |
| `OWNER` | Full access | All `ADMIN` + permission grant/revoke, last-admin protection | Yes (Read-Only) |

## PII Handling
- Passwords, JWTs, `secretKey`, `vnp_SecureHash`, and raw TOTP secrets are never logged or returned.
- `SupportTools.searchUsers` requires `ADMIN`/`OWNER` and masks `email`, `username`, `phone`, and `address` before passing data to the LLM.
- `VerificationMailListener` never logs recipient email addresses.
- `AccountPrivacyServiceImpl` + `UserAnonymizedBookingListener` anonymize user and historical booking/combo PII on account deletion (Decree 13/2023/ND-CP) while preserving financial ledger rows.
- `audit_log` stores immutable events protected by DB append-only triggers and SHA-256 hash chaining.
