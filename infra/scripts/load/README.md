# CinePlex k6 Load-Test Runner

> Batch runner for k6 scenarios in `infra/k6/` that exports raw JSON results, summary tables, and self-contained HTML SVG reports.

## Usage

```bash
# Run all 4 default scenarios (requires k6 and python3)
./infra/scripts/load/run-all.sh --base-url http://127.0.0.1:8888

# Run a single scenario
./infra/scripts/load/run-all.sh --base-url http://127.0.0.1:8888 --scenarios seat-hold-race

# Re-aggregate from an existing results directory
python3 ./infra/scripts/load/summary.py ./infra/scripts/load/results/
python3 ./infra/scripts/load/chart.py ./infra/scripts/load/results/ ./infra/scripts/load/results/report.html
```

## Notes

- Never run load tests against a production host or through Cloudflare CDN.
- `summary.py` supports both flat k6 v2 JSON and nested `values` schemas, computes `p99` from raw JSON, and separates `expected_409`/`expected_429` responses from `unexpected_5xx` errors.
