#!/usr/bin/env bash
set -euo pipefail

# Verify NTP clock synchronization (critical for TOTP MFA, JWT iat/exp, and VietQR 5m window)
if command -v timedatectl >/dev/null 2>&1; then
  timedatectl status | grep -E "System clock synchronized|NTP service"
elif command -v chronyc >/dev/null 2>&1; then
  chronyc tracking
else
  echo "Install timedatectl or chrony to verify NTP sync. Current UTC: $(date -u +%Y-%m-%dT%H:%M:%SZ)"
fi
