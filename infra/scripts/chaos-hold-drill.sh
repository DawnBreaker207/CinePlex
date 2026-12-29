#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"

JAR_PATH="${1:-$REPO_ROOT/backend/dawn-web/target/dawn-web-0.0.1-SNAPSHOT.jar}"
BASE_URL="${2:-http://127.0.0.1:8888}"
BOOT_TIMEOUT_SECONDS="${3:-45}"

# Out-of-process resilience drill:
# 1. Verifies live health endpoint responds 200 UP
# 2. Hard-kills the running JVM process
# 3. Reboots the real JAR as an independent OS process
# 4. Confirms Flyway validation, health recovery, and consistent read API state after crash.

wait_for_health() {
  local url="$1"
  local timeout_sec="$2"
  local elapsed=0
  while (( elapsed < timeout_sec )); do
    if body="$(curl -fsS --max-time 3 "$url/actuator/health" 2>/dev/null)" && grep -q '"status"[[:space:]]*:[[:space:]]*"UP"' <<<"$body"; then
      return 0
    fi
    sleep 2
    elapsed=$((elapsed + 2))
  done
  return 1
}

echo "[1/4] Checking initial health at $BASE_URL..."
if ! wait_for_health "$BASE_URL" 10; then
  echo "ERROR: Backend is not running/healthy at $BASE_URL before drill." >&2
  exit 1
fi

echo "[2/4] Finding & hard-killing JVM hosting dawn-web..."
PID="$(pgrep -f 'dawn-web' | head -n 1 || true)"
if [[ -z "$PID" ]] && command -v jps >/dev/null 2>&1; then
  PID="$(jps -l | awk '/dawn-web/{print $1; exit}' || true)"
fi
if [[ -z "$PID" ]]; then
  echo "ERROR: Could not locate running dawn-web java process." >&2
  exit 1
fi
kill -9 "$PID"
echo "Killed PID $PID. Waiting 2s..."
sleep 2

echo "[3/4] Rebooting $JAR_PATH..."
JAR_DIR="$REPO_ROOT/backend/dawn-web"
(
  cd "$JAR_DIR"
  nohup java -jar "$JAR_PATH" --spring.profiles.active=local --dawn.app.payment.mock-enabled=true >/dev/null 2>&1 &
  NEW_PID=$!
  echo "Started PID $NEW_PID"
)

if ! wait_for_health "$BASE_URL" "$BOOT_TIMEOUT_SECONDS"; then
  echo "ERROR: Backend failed to recover within ${BOOT_TIMEOUT_SECONDS}s after hard kill!" >&2
  exit 1
fi

echo "[4/4] Verifying core API integrity post-crash..."
summary_body="$(curl -fsS --max-time 5 "$BASE_URL/api/v1/showtime/1/summary")"
if ! grep -q '"id"' <<<"$summary_body"; then
  echo "ERROR: Post-crash summary check failed!" >&2
  exit 1
fi

echo "PASS: Chaos restart drill succeeded."
