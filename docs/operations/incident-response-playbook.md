# Incident Response Playbook (`docs/operations/incident-response-playbook.md`)

> Step-by-step triage and recovery procedures for payment outages, account takeovers, broken audit chains, and DLQ backlogs.

## 1. Payment Callback / VietQR Failures
1. Check Prometheus alerts (`Resilience4jCircuitBreakerOpen`, `OutboxDeadLetters`, `IdempotencyRedisUnavailable`).
2. Verify Redis health (`docker exec redis redis-cli ping`). Note: `POST /api/v1/payment/create` intentionally fails closed (`503`) if Redis is unavailable.
3. Inspect `GET /api/v1/payment/failed` (`ADMIN`/`OWNER`) and `payment` / `outbox` tables for `FAILED` or `DEAD` rows.
4. For VietQR webhook rejections, verify NTP drift (`infra/scripts/check-ntp-sync.sh`) and `VIETQR_WEBHOOK_SECRET`.

## 2. Suspected Account Takeover or Key Leak
1. Lock the compromised user (`PUT /api/v1/user/update/{id}/status`) — automatically revokes refresh tokens AND sets the `TokenRevocationService` Redis blocklist.
2. Rotate the RS256 signing key in `jwk_keys` (`DatabaseJwkSource.rotateKey()`) — existing tokens remain verifiable until expiry via the `VERIFY_ONLY` key.
3. Verify audit chain integrity via `GET /api/v1/audit-logs/verify`.

## 3. Broken Audit Chain Alert
1. Immediately freeze DB access credentials and inspect `audit_log` starting at `brokenAtId`.
2. Preserve a forensic dump before any remediation.

## 4. RabbitMQ DLQ Backlog
1. Check the RabbitMQ management UI (`:15672`) for `*.dlq` message counts.
2. Fix the root cause, then replay DLQ messages safely (consumers are idempotent via `processed_events`).
