#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"

YEAR_MONTH=""
OUTPUT_DIR="$REPO_ROOT/infra/archive-out"
MYSQL_CONTAINER="mysql"
DATABASE="booking_ticket"
S3_ENDPOINT=""
S3_BUCKET=""
VERIFY_ONLY=false

while [[ $# -gt 0 ]]; do
  case "$1" in
    --month) YEAR_MONTH="$2"; shift 2 ;;
    --output-dir) OUTPUT_DIR="$2"; shift 2 ;;
    --mysql-container) MYSQL_CONTAINER="$2"; shift 2 ;;
    --database) DATABASE="$2"; shift 2 ;;
    --s3-endpoint) S3_ENDPOINT="$2"; shift 2 ;;
    --s3-bucket) S3_BUCKET="$2"; shift 2 ;;
    --verify-only) VERIFY_ONLY=true; shift ;;
    *)
      echo "Unknown option: $1" >&2
      echo "Usage: $0 [--month YYYY-MM] [--output-dir DIR] [--mysql-container NAME] [--database DB] [--s3-endpoint URL] [--s3-bucket BUCKET] [--verify-only]" >&2
      exit 1
      ;;
  esac
done

if [[ -z "$YEAR_MONTH" ]]; then
  YEAR_MONTH="$(date -u -d 'last month' '+%Y-%m' 2>/dev/null || python3 -c "import datetime; t=datetime.date.today().replace(day=1)-datetime.timedelta(days=1); print(t.strftime('%Y-%m'))")"
fi

if ! [[ "$YEAR_MONTH" =~ ^[0-9]{4}-[0-9]{2}$ ]]; then
  echo "ERROR: Invalid month format '$YEAR_MONTH' (expected YYYY-MM)" >&2
  exit 1
fi

BUNDLE_DIR="$OUTPUT_DIR/$YEAR_MONTH"
SHA_FILE="$BUNDLE_DIR/manifest.sha256"
META_FILE="$BUNDLE_DIR/manifest.json"

if [[ "$VERIFY_ONLY" == "true" ]]; then
  if [[ ! -f "$SHA_FILE" ]]; then
    echo "ERROR: Missing checksum manifest: $SHA_FILE" >&2
    exit 1
  fi
  (cd "$BUNDLE_DIR" && sha256sum -c "manifest.sha256")
  echo "=== PASS: Archive bundle $YEAR_MONTH verified ==="
  exit 0
fi

# Read DB password silently from env or backend/dawn-web/.env (never print)
DB_PASSWORD="${SPRING_DATASOURCE_PASSWORD:-}"
if [[ -z "$DB_PASSWORD" && -f "$REPO_ROOT/backend/dawn-web/.env" ]]; then
  DB_PASSWORD="$(awk -F= '/^SPRING_DATASOURCE_PASSWORD=/{sub(/^[^=]*=/,""); gsub(/\r$/,""); print; exit}' "$REPO_ROOT/backend/dawn-web/.env")"
fi
if [[ -z "$DB_PASSWORD" ]]; then
  echo "ERROR: SPRING_DATASOURCE_PASSWORD is not set in environment or backend/dawn-web/.env" >&2
  exit 1
fi

START_DATE="${YEAR_MONTH}-01 00:00:00"
NEXT_MONTH="$(date -u -d "${YEAR_MONTH}-01 +1 month" '+%Y-%m-%d 00:00:00' 2>/dev/null || python3 -c "import datetime; d=datetime.date.fromisoformat('${YEAR_MONTH}-01'); nm=(d.replace(day=28)+datetime.timedelta(days=4)).replace(day=1); print(nm.strftime('%Y-%m-%d 00:00:00'))")"

mkdir -p "$BUNDLE_DIR"

export_gzip_query() {
  local sql="$1"
  local out_file="$2"
  docker exec -i -e MYSQL_PWD="$DB_PASSWORD" "$MYSQL_CONTAINER" \
    mysql -uroot --batch --raw "$DATABASE" <<<"$sql" | gzip -c > "$out_file"
}

AUDIT_FILE="$BUNDLE_DIR/audit_log_${YEAR_MONTH}.tsv.gz"
ORDERS_FILE="$BUNDLE_DIR/financial_orders_${YEAR_MONTH}.tsv.gz"

echo "Exporting $YEAR_MONTH from $DATABASE to $BUNDLE_DIR ..."

export_gzip_query "
SELECT id, action, entity, entity_id, actor_id, from_state, to_state, status, ip_address, prev_hash, entry_hash, created_at, metadata
FROM audit_log
WHERE created_at >= '$START_DATE' AND created_at < '$NEXT_MONTH'
ORDER BY id ASC;
" "$AUDIT_FILE"

export_gzip_query "
SELECT
  r.id AS reservation_id, r.reservation_code, r.user_id, r.channel, r.status,
  r.total_amount, r.combo_amount, r.discount_amount, r.created_at,
  t.name AS theater_name, rm.name AS room_name, m.title AS movie_title,
  s.show_date, s.show_time,
  tk.id AS ticket_id, tk.seat_label, tk.ticket_type, tk.price AS ticket_price,
  p.txn_ref, p.method AS pay_method, p.status AS pay_status, p.amount AS pay_amount, p.paid_at
FROM reservation r
JOIN showtime s ON s.id = r.showtime_id
JOIN room rm ON rm.id = s.room_id
JOIN theater t ON t.id = rm.theater_id
JOIN movie m ON m.id = s.movie_id
LEFT JOIN ticket tk ON tk.reservation_id = r.id
LEFT JOIN payment p ON p.reservation_code = r.reservation_code AND p.status = 'PAID'
WHERE r.status IN ('CONFIRMED', 'REFUNDED')
  AND r.created_at >= '$START_DATE' AND r.created_at < '$NEXT_MONTH'
ORDER BY r.id ASC, tk.id ASC;
" "$ORDERS_FILE"

CHAIN_LINE="$(docker exec -i -e MYSQL_PWD="$DB_PASSWORD" "$MYSQL_CONTAINER" \
  mysql -uroot --batch --skip-column-names "$DATABASE" <<EOF
SELECT COUNT(*), COALESCE(MIN(id), 0), COALESCE(MAX(id), 0),
       COALESCE((SELECT entry_hash FROM audit_log WHERE created_at >= '$START_DATE' AND created_at < '$NEXT_MONTH' AND entry_hash IS NOT NULL ORDER BY id DESC LIMIT 1), '')
FROM audit_log
WHERE created_at >= '$START_DATE' AND created_at < '$NEXT_MONTH';
EOF
)"

IFS=$'\t' read -r AUDIT_COUNT AUDIT_MIN AUDIT_MAX AUDIT_HEAD <<<"$CHAIN_LINE"

(
  cd "$BUNDLE_DIR"
  sha256sum "$(basename "$AUDIT_FILE")" "$(basename "$ORDERS_FILE")" > "manifest.sha256"
)

EXPORTED_UTC="$(date -u '+%Y-%m-%dT%H:%M:%SZ')"
cat > "$META_FILE" <<EOF
{
  "yearMonth": "$YEAR_MONTH",
  "exportedAtUtc": "$EXPORTED_UTC",
  "auditRowCount": ${AUDIT_COUNT:-0},
  "auditMinId": ${AUDIT_MIN:-0},
  "auditMaxId": ${AUDIT_MAX:-0},
  "auditHeadEntryHash": "${AUDIT_HEAD:-}",
  "files": [
    "$(basename "$AUDIT_FILE")",
    "$(basename "$ORDERS_FILE")"
  ]
}
EOF

echo "[OK] Exported & hashed $YEAR_MONTH -> $BUNDLE_DIR"

if [[ -n "$S3_ENDPOINT" && -n "$S3_BUCKET" ]]; then
  echo "Uploading bundle to s3://$S3_BUCKET/archive/$YEAR_MONTH/ via $S3_ENDPOINT ..."
  aws --endpoint-url "$S3_ENDPOINT" s3 cp "$BUNDLE_DIR" "s3://$S3_BUCKET/archive/$YEAR_MONTH/" --recursive
  echo "[OK] Uploaded to S3/SeaweedFS"
fi
