# CinePlex — Technical Debt Audit Supplement (`docs/archive/technical-debt-audit.md`)

> **[ARCHIVED — Snapshot 2026-12-28]** — Read-only audit snapshot from 2026-12-28; most items were resolved in subsequent phases (tracked in [master-plan.md](../architecture/master-plan.md)) and kept in `docs/archive/` for historical reference.

## P1

### Docs, API & Operations Configuration
- [endpoints.md](../api/endpoints.md) previously had route mismatches (`/swagger-ui.html`, `/seats/showtimes/...`, `/rooms/theater/...`, voucher calculate method) and lacked ~30 controller routes.
- [setup.md](../operations/setup.md) previously referenced `.example.env` at repo root instead of [infra/.example.env](../../infra/.example.env), and used `APP_API_URL` / `/assets/config.js` while [entrypoint.sh](../../frontend/docker/entrypoint.sh) generates `/assets/config.json` from `API_URL` loaded by [runtime-config.ts](../../frontend/src/app/core/config/runtime-config.ts).
- [database-schema.md](../architecture/database-schema.md) and [state-machine.md](../architecture/state-machine.md) had enum/status drift around `REFUNDED` in [ReservationStatus.java](../../backend/dawn-common/src/main/java/com/dawn/common/core/constant/ReservationStatus.java).
- [Collection.json](../postman/Collection.json) and [Environment.json](../postman/Environment.json) contained stale sample paths/variables.

### Backend & Reliability
- [VerificationMailListener.java](../../backend/dawn-notification/src/main/java/com/dawn/notification/service/VerificationMailListener.java) and [EmailService.java](../../backend/dawn-notification/src/main/java/com/dawn/notification/service/EmailService.java) previously logged recipient email addresses, violating Invariant `I4` in [INVARIANTS.md](../security/INVARIANTS.md).
- `dawn-common/pom.xml` previously declared `spring-security-test` without `test` scope.
- [OutboxPublisher.java](../../backend/dawn-common/src/main/java/com/dawn/common/core/outbox/OutboxPublisher.java) previously marked events `SENT` without broker publisher confirms.

## P2
- Frontend `PaymentStatus` and `PaymentMethod` enums in [enum.ts](../../frontend/src/app/core/constants/enum.ts) previously missed `FAILED` and `UNKNOWN` compared to [PaymentRefundDTO.java](../../backend/dawn-payment/src/main/java/com/dawn/payment/dto/response/PaymentRefundDTO.java), [PaymentRefundSupport.java](../../backend/dawn-payment/src/main/java/com/dawn/payment/service/impl/PaymentRefundSupport.java), and [payment.service.ts](../../frontend/src/app/domain/payment/data-access/payment.service.ts).
- [runtime-config.ts](../../frontend/src/app/core/config/runtime-config.ts) previously lacked an HTTP timeout during [app.config.ts](../../frontend/src/app/app.config.ts) initialization.
- Frontend lint previously reported 28 warnings (sub-`xs` text in [info.component.html](../../frontend/src/app/features/client/profile/info/info.component.html) and native `<select>` in [theater.component.html](../../frontend/src/app/features/client/home/components/theater-modal/theater.component.html)).
- [playwright.config.ts](../../frontend/playwright.config.ts) webServer previously started Angular only while [security.spec.ts](../../frontend/e2e/security.spec.ts) required port `8888`.
- [workflow.md](../agent/rules/workflow.md) and [testing.md](../agent/rules/testing.md) previously included `&&` examples incompatible with Windows PowerShell 5.1.

## Scope & Limitations
- Read-only snapshot; no source edits were performed during that audit.
