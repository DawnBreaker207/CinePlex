#!/usr/bin/env bash
set -euo pipefail
# Export encrypted backup metadata for APP_CRYPTO_MASTER_KEY verification (never writes raw secret to repo).
if [[ -z "${APP_CRYPTO_MASTER_KEY:-}" ]]; then
  echo "APP_CRYPTO_MASTER_KEY is not set" >&2
  exit 1
fi
OUT="${1:-./backups/master-key-fingerprint.sha256}"
mkdir -p "$(dirname "$OUT")"
printf "%s" "$APP_CRYPTO_MASTER_KEY" | sha256sum > "$OUT"
echo "Stored master key fingerprint at $OUT. Store the actual key inside your KMS / password vault."
