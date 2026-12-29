# Zero-Downtime Migration & Cutover Runbook (`docs/operations/migration-cutover-runbook.md`)

> Standard Flyway (`V19+`) Expand-and-Contract rollout, pre-flight verification, monitoring, and rollback procedure on MySQL 8.4.5.

Related architecture decision: [adr-001-db-scale-redesign-100m.md](../architecture/adr/adr-001-db-scale-redesign-100m.md).

## 1. Immutable Rules

- **Never modify already-applied migrations (`V1`–`V18`).** All schema changes must be added as `V19__...sql` or later.
- **Expand-and-Contract is mandatory for high-traffic tables:**
  1. **Expand:** add nullable columns / new tables / indexes with `ALGORITHM=INPLACE, LOCK=NONE` (plus application dual-write).
  2. **Backfill:** run bounded off-peak batches (`LIMIT 5000`, `SLEEP`).
  3. **Switch Reads:** switch queries to the new column once 100% backfilled.
  4. **Contract:** enforce `NOT NULL` / `DROP COLUMN` only in a subsequent release after all replicas run the new code.

## 2. Pre-Flight Checklist

- [ ] Take a snapshot / `mysqldump` per [backup-restore-runbook.md](./backup-restore-runbook.md).
- [ ] Verify `flyway_schema_history` has zero `success = 0` rows.
- [ ] Verify the new migration applies cleanly from `V1` -> `Vn` on Testcontainers `mysql:8.4.5`:
  ```powershell
  Set-Location D:\Code\CinePlex\backend
  .\mvnw.cmd test-compile failsafe:integration-test failsafe:verify -Pintegration -pl dawn-web
  ```
- [ ] Confirm `SchemaParityAndConstraintTest` passes 100% against JPA entities.

## 3. Cutover (Rolling Deploy)

1. Roll out the **Expand + Dual-write** release one backend replica at a time behind Nginx (`upstream backend_pool`).
2. Confirm Flyway logs report `Successfully applied` for the new version.
3. Monitor metrics for 15 minutes:
   - `cineplex.invariant.anomalies == 0`
   - `hikaricp.connections.pending == 0`
   - HTTP `5xx` rate == `0%`

## 4. Rollback Procedure

- **Failure during Expand:** roll traffic back to the previous image — because new columns remain nullable, older code continues operating without emergency `DROP` statements.
- **Severe data corruption:** pause writes via Nginx maintenance mode and restore from snapshot/binlog per [backup-restore-runbook.md](./backup-restore-runbook.md) and [incident-response-playbook.md](./incident-response-playbook.md).
