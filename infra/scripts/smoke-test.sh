#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${1:-${BASE_URL:-http://127.0.0.1:8888}}"
FRONTEND_URL="${2:-${FRONTEND_URL:-http://127.0.0.1:4200}}"

echo "1. Checking backend /actuator/health..."
health_body="$(curl -fsS --max-time 10 "$BASE_URL/actuator/health")"
if ! grep -q '"status"[[:space:]]*:[[:space:]]*"UP"' <<<"$health_body"; then
  echo "ERROR: Backend health is not UP: $health_body" >&2
  exit 1
fi
echo "   Health OK: UP"

echo "2. Checking public movies & JWKS endpoints..."
movies_code="$(curl -sS -o /dev/null -w '%{http_code}' --max-time 10 "$BASE_URL/api/v1/movie?page=0&size=5")"
if [[ "$movies_code" != "200" ]]; then
  echo "ERROR: Expected 200 from /api/v1/movie, got $movies_code" >&2
  exit 1
fi

jwks_headers="$(curl -sS -D - -o /dev/null --max-time 10 "$BASE_URL/.well-known/jwks.json")"
jwks_code="$(awk 'NR==1 {print $2}' <<<"$jwks_headers")"
if [[ "$jwks_code" != "200" ]]; then
  echo "ERROR: Expected 200 from /.well-known/jwks.json, got $jwks_code" >&2
  exit 1
fi
echo "   Public movies & JWKS OK (200)"

echo "3. Checking backend security headers..."
for header in X-Content-Type-Options X-Frame-Options Referrer-Policy Permissions-Policy; do
  if grep -qi "^${header}:" <<<"$jwks_headers"; then
    echo "   Header OK: $header"
  else
    echo "WARN: Missing security header: $header" >&2
  fi
done

echo "4. Checking frontend availability (optional)..."
if fe_code="$(curl -sS -I -o /dev/null -w '%{http_code}' --max-time 5 "$FRONTEND_URL" 2>/dev/null)" && [[ "$fe_code" =~ ^[23] ]]; then
  echo "   Frontend OK ($fe_code) at $FRONTEND_URL"
else
  echo "WARN: Frontend not reachable at $FRONTEND_URL (start ng serve to test UI)" >&2
fi

echo "Smoke test completed."
