# Backup & Restore Runbook (`docs/operations/backup-restore-runbook.md`)

> Daily encrypted-checksum MySQL backup procedure, restore drill steps, and master-key handling.

## Daily MySQL Backup
```bash
export MYSQL_ROOT_PASSWORD='<secret>'
export BACKUP_DIR='/var/backups/cineplex'
./infra/scripts/backup.sh
```
Produces a gzipped dump with a `.sha256` checksum alongside it. Retain 30 days off-host.

## Restore Drill
```bash
export MYSQL_ROOT_PASSWORD='<secret>'
./infra/scripts/restore.sh /var/backups/cineplex/booking_ticket_YYYYMMDDTHHMMSSZ.sql.gz
```
After restore:
1. Run `GET /api/v1/actuator/health` and verify Flyway history matches the deployed JAR.
2. Run `GET /api/v1/audit-logs/verify` to confirm SHA-256 audit chain integrity.
3. Verify `InvariantAuditJob` reports `0` anomalies.

## Master Key Safety
Store `APP_CRYPTO_MASTER_KEY` separately from database dumps (password manager / KMS / offline vault). Without it, encrypted `jwk_keys` private keys and `user_totp_secrets` cannot be decrypted.
