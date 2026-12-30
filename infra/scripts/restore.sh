#!/usr/bin/env bash
set -euo pipefail

# CinePlex MySQL restore script
BACKUP_FILE="${1:-}"
DB_CONTAINER="${DB_CONTAINER:-mysql}"
DB_NAME="${DB_NAME:-booking_ticket}"
DB_USER="${DB_USER:-root}"

if [[ -z "$BACKUP_FILE" || ! -f "$BACKUP_FILE" ]]; then
  echo "Usage: $0 <path-to-backup.sql.gz>" >&2
  exit 1
fi

if [[ -f "${BACKUP_FILE}.sha256" ]]; then
  sha256sum -c "${BACKUP_FILE}.sha256"
fi

echo "[restore] Restoring ${BACKUP_FILE} into ${DB_NAME} on container ${DB_CONTAINER}"
gunzip -c "$BACKUP_FILE" | docker exec -i "$DB_CONTAINER" mysql -u"$DB_USER" -p"${MYSQL_ROOT_PASSWORD}" "$DB_NAME"
echo "[restore] Complete."
