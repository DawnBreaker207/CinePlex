#!/usr/bin/env python3
"""Summarize k6 --summary-export JSONs into one comparison table (stdlib only).
Handles both k6 v2 flat schema and legacy nested 'values' schema.
p99 is computed from the paired raw JSON when present.
Usage: python infra/scripts/load/summary.py infra/scripts/load/results/
"""
import glob
import json
import os
import sys


def vals(metric):
    if not isinstance(metric, dict):
        return {}
    if any(k in metric for k in ("passes", "count", "rate", "p(50)", "med", "avg")):
        return metric
    return metric.get("values", {})


def num(v, default=0):
    return v if isinstance(v, (int, float)) else default


def p99_from_raw(path):
    samples = []
    try:
        with open(path, encoding="utf-8") as f:
            for line in f:
                try:
                    obj = json.loads(line)
                except Exception:  # noqa: BLE001
                    continue
                if obj.get("type") == "Point" and obj.get("metric") == "http_req_duration":
                    samples.append(obj.get("data", {}).get("value", 0))
    except OSError:
        return None
    if not samples:
        return None
    samples.sort()
    return samples[min(int(0.99 * len(samples)), len(samples) - 1)]


def ms(v):
    return f"{v:.1f}" if isinstance(v, (int, float)) else "-"


def main():
    folder = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), "results")
    files = sorted(glob.glob(os.path.join(folder, "*.summary.json")))
    if not files:
        print(f"no *.summary.json in {folder}")
        return 1
    print(f"{'scenario':<20}{'checks%':<10}{'p50':<9}{'p95':<9}{'p99':<9}{'req/s':<8}{'409':<6}{'429':<6}{'5xx':<6}")
    for f in files:
        name = os.path.basename(f).replace(".summary.json", "")
        try:
            with open(f, encoding="utf-8") as fh:
                data = json.load(fh)
        except Exception as exc:  # noqa: BLE001
            print(f"{name:<20}UNREADABLE {exc}")
            continue
        m = data.get("metrics", {})
        checks = vals(m.get("checks", {}))
        passes, fails = num(checks.get("passes")), num(checks.get("fails"))
        rate = passes / max(passes + fails, 1) * 100
        hd = vals(m.get("http_req_duration", {}))
        p50 = hd.get("p(50)", hd.get("med"))
        p99 = p99_from_raw(f[:-len(".summary.json")] + ".json")
        rps = num(vals(m.get("http_reqs", {})).get("rate"))
        c409 = num(vals(m.get("expected_409", {})).get("count"))
        c429 = num(vals(m.get("expected_429", {})).get("count"))
        c5xx = num(vals(m.get("unexpected_5xx", {})).get("count"))
        print(f"{name:<20}{rate:<10.1f}{ms(p50):<9}{ms(hd.get('p(95)')):<9}{ms(p99):<9}{rps:<8.1f}{c409:<6.0f}{c429:<6.0f}{c5xx:<6.0f}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
