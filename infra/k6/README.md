# CinePlex k6 Load & Stress Testing

> k6 performance, flash-sale concurrency, SSE fan-out, and soak test suites targeting CinePlex backend endpoints.

## Scenarios

| Script | Purpose |
| --- | --- |
| `cineplex-load.js` | Parallel `ramp_up` (10 -> 50 -> 100 VUs) and `constant_load` (20 VUs) baseline (`http_req_failed < 1%`, `p(95) < 500ms`, `p(99) < 1000ms`) |
| `seat-hold-race.js` | 500–1000 VUs competing for 1 seat (`seatHold`) to verify `winners == 1` and `5xx == 0` |
| `sse-fanout-load.js` | Concurrent SSE showtime stream fan-out burst test |
| `soak-and-race.js` | Sustained connection and memory soak test with concurrent seat races |

## Run Single Scenario

```bash
# Local k6 binary
k6 run -e BASE_URL=http://127.0.0.1:8888 infra/k6/cineplex-load.js

# Via Docker without local k6 installation
docker run --rm -i -v "${PWD}/infra/k6:/scripts" grafana/k6 run \
  -e BASE_URL=http://host.docker.internal:8888 /scripts/cineplex-load.js
```

For full multi-scenario runs and HTML report generation, see [../scripts/load/README.md](../scripts/load/README.md).
