# CinePlex Operations Runbooks (`docs/operations/runbooks.md`)

> Consolidated production readiness checklist, incident response playbook, backup/restore procedures, and zero-downtime Flyway migration cutover runbook.

---

## 1. Production Readiness Checklist

Pre-launch verification checklist for Single-Brand CinePlex production deployments:

- [ ] Secrets provisioned in runtime env (never committed): `APP_CRYPTO_MASTER_KEY` (32-byte base64), `SPRING_DATASOURCE_PASSWORD`, `REDIS_HOST`, `RABBITMQ_HOST`, `VNPAY_*`, `MOMO_*`, `VIETQR_WEBHOOK_SECRET`, `OPEN_ROUTER_API_KEY`, `TMDB_API_KEY`, `S3_*`.
- [ ] Profile `prod` active (`SPRING_PROFILES_ACTIVE=prod`); confirm `dawn.app.payment.mock-enabled=false`, `app.security.enabled=true`, `app.mfa.enforce-admins=true`, Swagger/OpenAPI disabled.
- [ ] NTP clock synchronization verified (`infra/scripts/check-ntp-sync.sh`) for TOTP MFA, JWT `iat`/`exp`, and the VietQR 5-minute webhook window.
- [ ] Flyway migrations applied cleanly (`validate-on-migrate: true`).
- [ ] `GET /.well-known/jwks.json` returns the active RS256 public key (no private `d` component).
- [ ] `GET /api/v1/audit-logs/verify` returns `valid: true`.
- [ ] Nginx config passes `nginx -t`, `server_tokens off`, rate limits, and CSP active.
- [ ] Prometheus alert rules loaded (`Resilience4jCircuitBreakerOpen`, `OutboxDeadLetters`, `BulkheadSaturated`, `RedisVelocityFailOpen`, `IdempotencyRedisUnavailable`).
- [ ] Automated DB backup tested end-to-end (`infra/scripts/backup.sh` & `restore.sh`).

---

## 2. Incident Response Playbook

Step-by-step triage and recovery procedures for payment outages, account takeovers, broken audit chains, and DLQ backlogs.

### 2.1. Payment Callback / VietQR Failures
1. Check Prometheus alerts (`Resilience4jCircuitBreakerOpen`, `OutboxDeadLetters`, `IdempotencyRedisUnavailable`).
2. Verify Redis health (`docker exec redis redis-cli ping`). Note: `POST /api/v1/payment/create` intentionally fails closed (`503`) if Redis is unavailable.
3. Inspect `GET /api/v1/payment/failed` (`ADMIN`/`OWNER`) and `payment` / `outbox` tables for `FAILED` or `DEAD` rows.
4. For VietQR webhook rejections, verify NTP drift (`infra/scripts/check-ntp-sync.sh`) and `VIETQR_WEBHOOK_SECRET`.

### 2.2. Suspected Account Takeover or Key Leak
1. Lock the compromised user (`PUT /api/v1/user/update/{id}/status`) — automatically revokes refresh tokens AND sets the `TokenRevocationService` Redis blocklist.
2. Rotate the RS256 signing key in `jwk_keys` (`DatabaseJwkSource.rotateKey()`) — existing tokens remain verifiable until expiry via the `VERIFY_ONLY` key.
3. Verify audit chain integrity via `GET /api/v1/audit-logs/verify`.

### 2.3. Broken Audit Chain Alert
1. Immediately freeze DB access credentials and inspect `audit_log` starting at `brokenAtId`.
2. Preserve a forensic dump before any remediation.

### 2.4. RabbitMQ DLQ Backlog
1. Check the RabbitMQ management UI (`:15672`) for `*.dlq` message counts.
2. Fix the root cause, then replay DLQ messages safely (consumers are idempotent via `processed_events`).

---

## 3. Backup & Restore Runbook

### 3.1. Daily MySQL Backup
```bash
export MYSQL_ROOT_PASSWORD='<secret>'
export BACKUP_DIR='/var/backups/cineplex'
./infra/scripts/backup.sh
```
Produces a gzipped dump with a `.sha256` checksum alongside it. Retain 30 days off-host.

### 3.2. Restore Drill
```bash
export MYSQL_ROOT_PASSWORD='<secret>'
./infra/scripts/restore.sh /var/backups/cineplex/booking_ticket_YYYYMMDDTHHMMSSZ.sql.gz
```
After restore:
1. Run `GET /api/v1/actuator/health` and verify Flyway history matches the deployed JAR.
2. Run `GET /api/v1/audit-logs/verify` to confirm SHA-256 audit chain integrity.
3. Verify `InvariantAuditJob` reports `0` anomalies.

### 3.3. Master Key Safety
Store `APP_CRYPTO_MASTER_KEY` separately from database dumps (password manager / KMS / offline vault). Without it, encrypted `jwk_keys` private keys and `user_totp_secrets` cannot be decrypted.

---

## 4. Zero-Downtime Migration & Cutover Runbook

Standard Flyway Expand-and-Contract rollout, pre-flight verification, monitoring, and rollback procedure on MySQL 8.4.5. Related ADR: [adr-001-db-scale-redesign-100m.md](../architecture/adr/adr-001-db-scale-redesign-100m.md).

### 4.1. Immutable Rules
- **Never modify already-applied migrations.** All schema changes must be added as new versioned `V<next>__...sql` migrations.
- **Expand-and-Contract is mandatory for high-traffic tables:**
  1. **Expand:** add nullable columns / new tables / indexes with `ALGORITHM=INPLACE, LOCK=NONE` (plus application dual-write).
  2. **Backfill:** run bounded off-peak batches (`LIMIT 5000`, `SLEEP`).
  3. **Switch Reads:** switch queries to the new column once 100% backfilled.
  4. **Contract:** enforce `NOT NULL` / `DROP COLUMN` only in a subsequent release after all replicas run the new code.

### 4.2. Pre-Flight Checklist
- [ ] Take a snapshot / `mysqldump` per Section 3 above.
- [ ] Verify `flyway_schema_history` has zero `success = 0` rows.
- [ ] Verify the new migration applies cleanly from `V1` -> `Vn` on Testcontainers `mysql:8.4.5`:
  ```powershell
  Set-Location backend
  .\mvnw.cmd test-compile failsafe:integration-test failsafe:verify -Pintegration -pl dawn-web
  ```
- [ ] Confirm `SchemaParityAndConstraintTest` passes 100% against JPA entities.

### 4.3. Cutover (Rolling Deploy)
1. Roll out the **Expand + Dual-write** release one backend replica at a time behind Nginx (`upstream backend_pool`).
2. Confirm Flyway logs report `Successfully applied` for the new version.
3. Monitor metrics for 15 minutes:
   - `cineplex.invariant.anomalies == 0`
   - `hikaricp.connections.pending == 0`
   - HTTP `5xx` rate == `0%`

### 4.4. Rollback Procedure
- **Failure during Expand:** roll traffic back to the previous image — because new columns remain nullable, older code continues operating without emergency `DROP` statements.
- **Severe data corruption:** pause writes via Nginx maintenance mode and restore from snapshot/binlog per Sections 2 and 3 above.
