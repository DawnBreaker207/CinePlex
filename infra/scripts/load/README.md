# CinePlex k6 Load-Test Runner

Chạy tập trung các kịch bản k6 trong `infra/scripts/` và xuất bảng tổng hợp + báo cáo HTML tự chứa (inline SVG, chỉ dùng Python stdlib).

## Cách chạy

```powershell
# Chạy toàn bộ 4 kịch bản mặc định (yêu cầu k6 + python)
.\infra\scripts\load\run-all.ps1 -BaseUrl http://127.0.0.1:8888

# Chạy lẻ 1 kịch bản
.\infra\scripts\load\run-all.ps1 -BaseUrl http://127.0.0.1:8888 -Scenarios seat_hold_storm

# Tổng hợp lại từ thư mục results có sẵn
python .\infra\scripts\load\summary.py .\infra\scripts\load\results\
python .\infra\scripts\load\chart.py .\infra\scripts\load\results\ .\infra\scripts\load\results\report.html
```

## Lưu ý
- Không chạy load test trên cùng host production hoặc đi qua Cloudflare CDN.
- `summary.py` hỗ trợ cả schema k6 v2 phẳng và schema `values` lồng nhau, tính `p99` từ raw JSON, đồng thời tách riêng `expected_409`/`expected_429` khỏi lỗi `unexpected_5xx`.
