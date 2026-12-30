#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
K6_ROOT="$(cd "$SCRIPT_DIR/../../k6" && pwd)"

BASE_URL="http://127.0.0.1:8888"
OUT_DIR="$SCRIPT_DIR/results"
SCENARIOS=("cineplex-load" "seat-hold-race" "sse-fanout-load" "soak-and-race")

while [[ $# -gt 0 ]]; do
  case "$1" in
    --base-url) BASE_URL="$2"; shift 2 ;;
    --out-dir) OUT_DIR="$2"; shift 2 ;;
    --scenarios)
      IFS=' ,' read -r -a SCENARIOS <<<"$2"
      shift 2
      ;;
    *)
      echo "Unknown option: $1" >&2
      echo "Usage: $0 [--base-url URL] [--out-dir DIR] [--scenarios 's1 s2']" >&2
      exit 1
      ;;
  esac
done

if ! command -v k6 >/dev/null 2>&1; then
  echo "ERROR: k6 is not installed or not on PATH." >&2
  exit 1
fi

mkdir -p "$OUT_DIR"
STAMP="$(date '+%Y%m%d-%H%M')"

for name in "${SCENARIOS[@]}"; do
  script_path="$K6_ROOT/${name}.js"
  if [[ ! -f "$script_path" ]]; then
    echo "WARN: Skipping missing scenario: $script_path" >&2
    continue
  fi
  raw_out="$OUT_DIR/${name}-${STAMP}.json"
  sum_out="$OUT_DIR/${name}-${STAMP}.summary.json"
  echo "=== Running $name against $BASE_URL ==="
  if ! k6 run -e "BASE_URL=$BASE_URL" --out "json=$raw_out" --summary-export "$sum_out" "$script_path"; then
    echo "WARN: Scenario $name exited with non-zero status" >&2
  fi
done

PYTHON_BIN=""
if command -v python3 >/dev/null 2>&1; then
  PYTHON_BIN="python3"
elif command -v python >/dev/null 2>&1; then
  PYTHON_BIN="python"
fi

if [[ -n "$PYTHON_BIN" ]]; then
  "$PYTHON_BIN" "$SCRIPT_DIR/summary.py" "$OUT_DIR"
  "$PYTHON_BIN" "$SCRIPT_DIR/chart.py" "$OUT_DIR" "$OUT_DIR/report-${STAMP}.html"
else
  echo "WARN: Python not found; skipping summary table and HTML chart generation." >&2
fi
