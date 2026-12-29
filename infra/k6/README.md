# CinePlex Load & Stress Testing (`k6`)

Mô phỏng theo mẫu [Realtime/docs/stress-test.md](../../../Realtime/docs/stress-test.md):
- Chạy song song 2 kịch bản (`ramp_up` 10 → 50 → 100 VUs và `constant_load` 20 VUs).
- Threshold: `http_req_failed < 1%`, `p(95) < 500ms`, `p(99) < 1000ms`.
- Kiểm chứng trực tiếp hiệu quả của `V14`/`V15` composite indexes, `gzip` (`server.compression`), và `ShowtimeSummaryReadService` (`JdbcClient` + Virtual Threads fan-out).

## Chạy test
```powershell
# Cần cài k6 (winget install k6.k6) hoặc chạy qua Docker:
k6 run infra/k6/cineplex-load.js

# Hoặc Docker không cần cài local:
docker run --rm -i -v "${PWD}\infra\k6:/scripts" grafana/k6 run -e BASE_URL=http://host.docker.internal:8888 /scripts/cineplex-load.js
```
Kết quả tự xuất ra `infra/k6/k6-results-report.md`.
