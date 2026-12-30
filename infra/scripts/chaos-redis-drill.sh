#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${1:-http://localhost:8888}"
REDIS_CONTAINER="${2:-redis}"
RECOVERY_WAIT_SECONDS="${3:-15}"

echo "=== CinePlex Chaos Drill: Redis Outage & Recovery ==="

# 1. Baseline check
base_code="$(curl -sS -o /dev/null -w '%{http_code}' --max-time 10 "$BASE_URL/api/v1/pricing")"
if [[ "$base_code" != "200" ]]; then
  echo "ERROR: Baseline /api/v1/pricing failed: $base_code" >&2
  exit 1
fi
echo "[OK] Baseline /pricing -> 200"

cleanup() {
  echo "[RECOVER] Ensuring Redis container '$REDIS_CONTAINER' is started..."
  docker start "$REDIS_CONTAINER" >/dev/null 2>&1 || true
}
trap cleanup EXIT

# 2. Stop Redis container
echo "[CHAOS] Stopping Redis container '$REDIS_CONTAINER'..."
docker stop "$REDIS_CONTAINER" >/dev/null
sleep 2

# 3. Verify graceful fail-open on public cached reads (TwoTierCache falls back to DB/L1)
degraded_pricing="$(curl -sS -o /dev/null -w '%{http_code}' --max-time 10 "$BASE_URL/api/v1/pricing")"
if [[ "$degraded_pricing" != "200" ]]; then
  echo "ERROR: Expected /pricing 200 (fail-open fallback) during Redis outage, got $degraded_pricing" >&2
  exit 1
fi
echo "[OK] During Redis outage: /pricing -> 200 (TwoTierCache fail-open)"

degraded_seats="$(curl -sS -o /dev/null -w '%{http_code}' --max-time 10 "$BASE_URL/api/v1/seats/showtime/1")"
if [[ "$degraded_seats" != "200" ]]; then
  echo "ERROR: Expected /seats/showtime/1 200 during Redis outage, got $degraded_seats" >&2
  exit 1
fi
echo "[OK] During Redis outage: /seats/showtime/1 -> 200 (MySQL fast-path unaffected)"

# 4. Verify refresh-token endpoint doesn't 500 without cookie
refresh_code="$(curl -sS -X POST -o /dev/null -w '%{http_code}' --max-time 10 "$BASE_URL/api/v1/auth/refresh-token")"
if [[ "$refresh_code" != "204" ]]; then
  echo "ERROR: Expected refresh-token 204, got $refresh_code" >&2
  exit 1
fi
echo "[OK] During Redis outage: POST /auth/refresh-token -> 204"

# 5. Restore Redis container
echo "[RECOVER] Starting Redis container '$REDIS_CONTAINER'..."
docker start "$REDIS_CONTAINER" >/dev/null

# 6. Wait for Redis readiness and verify Pub/Sub listener re-attaches / API healthy
recovered=false
for ((i = 0; i < RECOVERY_WAIT_SECONDS; i++)); do
  if [[ "$(docker exec "$REDIS_CONTAINER" redis-cli ping 2>/dev/null || true)" == "PONG" ]]; then
    recovered=true
    break
  fi
  sleep 1
done
if [[ "$recovered" != "true" ]]; then
  echo "ERROR: Redis did not recover within ${RECOVERY_WAIT_SECONDS}s" >&2
  exit 1
fi

sub_count=0
for ((i = 0; i < RECOVERY_WAIT_SECONDS; i++)); do
  count="$(docker exec "$REDIS_CONTAINER" redis-cli --raw PUBSUB NUMSUB cineplex:cache:evict 2>/dev/null | sed -n '2p' | tr -d '\r' || echo 0)"
  if [[ "${count:-0}" -ge 1 ]]; then
    sub_count="$count"
    break
  fi
  sleep 1
done
if [[ "$sub_count" -lt 1 ]]; then
  echo "ERROR: Pub/Sub listener did not re-subscribe to cineplex:cache:evict within ${RECOVERY_WAIT_SECONDS}s" >&2
  exit 1
fi

post_pricing="$(curl -sS -o /dev/null -w '%{http_code}' --max-time 10 "$BASE_URL/api/v1/pricing")"
if [[ "$post_pricing" != "200" ]]; then
  echo "ERROR: Post-recovery /pricing failed: $post_pricing" >&2
  exit 1
fi
echo "[OK] Post-recovery: /pricing -> 200 | Redis PING=PONG | PUBSUB NUMSUB cineplex:cache:evict -> $sub_count"
echo "=== PASS: Redis Chaos Drill Complete ==="
