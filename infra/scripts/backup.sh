#!/usr/bin/env bash
set -euo pipefail

# CinePlex MySQL backup script (single-brand)
BACKUP_DIR="${BACKUP_DIR:-./backups}"
DB_CONTAINER="${DB_CONTAINER:-mysql}"
DB_NAME="${DB_NAME:-booking_ticket}"
DB_USER="${DB_USER:-root}"
STAMP="$(date -u +%Y%m%dT%H%M%SZ)"
OUT_FILE="${BACKUP_DIR}/${DB_NAME}_${STAMP}.sql.gz"

mkdir -p "$BACKUP_DIR"
echo "[backup] Dumping ${DB_NAME} from container ${DB_CONTAINER} -> ${OUT_FILE}"
docker exec "$DB_CONTAINER" mysqldump -u"$DB_USER" -p"${MYSQL_ROOT_PASSWORD}" --single-transaction --routines --triggers "$DB_NAME" | gzip > "$OUT_FILE"
sha256sum "$OUT_FILE" > "${OUT_FILE}.sha256"
echo "[backup] Complete: ${OUT_FILE}"
