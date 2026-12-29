#!/usr/bin/env bash
set -euo pipefail

ENV_FILE="${1:-.env}"
HEALTH_URL="${2:-http://localhost:8888/actuator/health}"
MAX_ATTEMPTS="${3:-12}"
DELAY_SECONDS="${4:-10}"

# 1. Pre-deploy env guard (checks required keys are present and non-empty without printing values).
REQUIRED_KEYS=("SPRING_DATASOURCE_URL" "SPRING_DATASOURCE_USERNAME" "SPRING_DATASOURCE_PASSWORD" "JWT_SECRET")

if [[ -f "$ENV_FILE" ]]; then
  missing=()
  for key in "${REQUIRED_KEYS[@]}"; do
    val="$(awk -F= -v k="$key" '!/^[[:space:]]*#/ && NF { gsub(/^[[:space:]]+|[[:space:]]+$/, "", $1); if ($1 == k) { sub(/^[^=]*=/, ""); gsub(/^[[:space:]]+|[[:space:]]+$/, ""); print; exit } }' "$ENV_FILE")"
    if [[ -z "$val" ]]; then
      missing+=("$key")
    fi
  done
  if (( ${#missing[@]} > 0 )); then
    echo "ERROR: Missing required env keys in $ENV_FILE: ${missing[*]}" >&2
    exit 1
  fi
  echo "Env guard OK ($ENV_FILE)."
else
  echo "WARN: Env file '$ENV_FILE' not found; skipping file check." >&2
fi

# 2. Bounded healthcheck retry loop (safe for Flyway migrations on first boot).
for ((i = 1; i <= MAX_ATTEMPTS; i++)); do
  if body="$(curl -fsS --max-time 5 "$HEALTH_URL" 2>/dev/null)" && grep -q '"status"[[:space:]]*:[[:space:]]*"UP"' <<<"$body"; then
    echo "Healthcheck UP on attempt $i/$MAX_ATTEMPTS."
    exit 0
  fi
  echo "Healthcheck attempt $i/$MAX_ATTEMPTS not ready yet..."
  if (( i < MAX_ATTEMPTS )); then
    sleep "$DELAY_SECONDS"
  fi
done

echo "ERROR: Healthcheck failed after $MAX_ATTEMPTS attempts: $HEALTH_URL" >&2
exit 1
