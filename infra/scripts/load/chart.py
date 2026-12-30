#!/usr/bin/env python3
"""Build one self-contained HTML report (inline SVG charts) from k6 raw JSONs.
Usage: python infra/scripts/load/chart.py infra/scripts/load/results/ report.html
No third-party dependencies, no network required.
"""
import glob
import json
import os
import sys
from datetime import datetime

BUCKET = 10


def parse_ts(s):
    try:
        return datetime.fromisoformat(s.replace("Z", "+00:00")).timestamp()
    except Exception:  # noqa: BLE001
        return None


def load_points(path):
    lat, status = [], []
    with open(path, encoding="utf-8") as f:
        for line in f:
            try:
                obj = json.loads(line)
            except Exception:  # noqa: BLE001
                continue
            if obj.get("type") != "Point":
                continue
            metric, data = obj.get("metric"), obj.get("data", {})
            ts = parse_ts(data.get("time", ""))
            if ts is None:
                continue
            tag_status = str((data.get("tags") or {}).get("status", ""))
            if metric == "http_req_duration":
                lat.append((ts, data.get("value", 0), tag_status))
            elif metric == "http_reqs":
                status.append((ts, tag_status))
    return lat, status


def pct(values, p):
    if not values:
        return 0
    s = sorted(values)
    return s[min(int(p / 100 * len(s)), len(s) - 1)]


def buckets(lat, status):
    if not lat:
        return []
    t0 = int(min(t for t, _, _ in lat) // BUCKET * BUCKET)
    t1 = int(max(t for t, _, _ in lat) // BUCKET * BUCKET)
    out = []
    for b in range(t0, t1 + 1, BUCKET):
        lv = [v for t, v, _ in lat if b <= t < b + BUCKET]
        sv = [s for t, s in status if b <= t < b + BUCKET]
        n = len(sv) or 1
        out.append({
            "p95": pct(lv, 95),
            "avg": sum(lv) / max(len(lv), 1),
            "rps": len(sv) / BUCKET,
            "err": sum(1 for s in sv if s.startswith("5") or s == "0") / n * 100,
            "r429": sum(1 for s in sv if s == "429") / n * 100,
        })
    return out


def svg(series_list, yfmt, title, height=140, width=640):
    top, bot, left = 10, 22, 52
    vmax = max([v for _, vals in series_list for v in vals] + [1])
    n = max(len(vals) for _, vals in series_list)
    out = [f"<h3>{title}</h3><svg width='{width}' height='{height + top + bot}' style='border:1px solid #2a2a32;border-radius:8px;background:#121216'>"]
    colors = ["#e11d48", "#fbbf24", "#4ade80", "#60a5fa"]
    for si, (name, vals) in enumerate(series_list):
        pts = [
            f"{left + (i / max(n - 1, 1)) * (width - left - 10):.0f},{top + height - (v / vmax) * height:.0f}"
            for i, v in enumerate(vals)
        ]
        out.append(f"<polyline fill='none' stroke='{colors[si % 4]}' stroke-width='2' points='{' '.join(pts)}'/>")
        out.append(f"<text x='{width - 10}' y='{top + 14 + si * 14}' font-size='11' text-anchor='end' fill='{colors[si % 4]}'>{name} (max {yfmt(vmax)})</text>")
    out.append(f"<text x='6' y='{top + 10}' font-size='11' fill='#9898a6'>{yfmt(vmax)}</text>")
    out.append(f"<text x='6' y='{top + height}' font-size='11' fill='#9898a6'>0</text></svg>")
    return "\n".join(out)


def main():
    folder = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), "results")
    out_path = sys.argv[2] if len(sys.argv) > 2 else os.path.join(folder, "report.html")
    files = [f for f in sorted(glob.glob(os.path.join(folder, "*.json"))) if not f.endswith(".summary.json")]
    if not files:
        print(f"no raw result JSON in {folder}")
        return 1
    parts = [
        "<html><head><meta charset='utf-8'><title>CinePlex k6 Report</title>"
        "<style>body{font-family:system-ui,sans-serif;background:#0a0a0c;color:#f4f4f6;padding:24px}"
        "h1,h2{margin:16px 0 8px}h3{font-size:13px;color:#9898a6;margin:12px 0 4px}</style></head>"
        "<body><h1>CinePlex k6 Load Report</h1>"
    ]
    for f in files:
        name = os.path.basename(f)[:-len(".json")]
        lat, status = load_points(f)
        b = buckets(lat, status)
        parts.append(f"<h2>{name} <small style='color:#9898a6'>({len(lat)} samples)</small></h2>")
        if not b:
            parts.append("<p>No data points recorded.</p>")
            continue
        parts.append(svg([("p95 ms", [x["p95"] for x in b]), ("avg ms", [x["avg"] for x in b])], lambda v: f"{v:.0f}ms", "Latency"))
        parts.append(svg([("req/s", [x["rps"] for x in b])], lambda v: f"{v:.1f}/s", "Throughput"))
        parts.append(svg([("5xx %", [x["err"] for x in b]), ("429 %", [x["r429"] for x in b])], lambda v: f"{v:.1f}%", "Error / Rate-Limit"))
    parts.append("</body></html>")
    with open(out_path, "w", encoding="utf-8") as fh:
        fh.write("\n".join(parts))
    print(f"wrote {out_path} ({len(files)} scenarios)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
