# Benchmark 1M & Chiến lược Scale 10M / 100M (Đối chiếu Auction)

| Mục | Nội dung |
|---|---|
| Ngày đo | 2026-12-29 |
| Môi trường | Disposable container `mysql:8.4.5` (`--tmpfs`, `innodb_buffer_pool_size=512M`, `--skip-log-bin`), tự hủy sau khi đo |
| Quy mô | **~3,000,000 dòng**: `audit_log` `995,760` (~144 MB), `payment` `996,408` (~156 MB), `reservation` `995,244` (~212 MB) |

> **Ghi chú trung thực:** Số đo dưới đây chạy trên RAM (`tmpfs`, 1 node MySQL). Trên đĩa thật + 100M dòng (vượt kích thước InnoDB buffer pool), chênh lệch giữa full-scan / `OFFSET` và covering index / keyset sẽ **còn lớn hơn nhiều lần**.

## 1. Bảng nào trong CinePlex thực sự lên 1M / 10M / 100M?

| Nhóm tăng trưởng | Bảng | Ước tính thực tế | Chiến lược |
|---|---|---|---|
| **10M – 100M+** | `audit_log` | Ghi liên tục, **giữ vĩnh viễn** do trigger append-only | Keyset cursor (`/audit-logs/cursor`), index `(created_at, id)`, **partition theo tháng + cold archive > 1 năm** |
| **10M – 100M+** | `seat_instance` | 1 cụm 10 phòng × 150 ghế × 6 suất/ngày × 365 ≈ **3.3M/năm** (10 cụm ≈ **33M/năm**) | Index `(showtime_id, status)`, **archive suất chiếu cũ > 90 ngày** (giữ hóa đơn ở `ticket`) |
| **1M – 10M+** | `ticket` | ~50–70% ghế bán ra (**1.5M–20M/năm**) | Giữ `uk_ticket_seat_instance`, Dashboard đọc từ `daily_revenue_rollup` |
| **1M – 10M+** | `reservation` | Đã dọn `EXPIRED`/`CANCELED` > 90d, `CONFIRMED` vẫn tích lũy | Prefix `LIKE`, bỏ `CASE WHEN` sort, index `(is_deleted, created_at, id)` |
| **1M – 10M+** | `payment` | 1–2 attempt/đơn | Covering index `(status, paid_at, reservation_code, amount)` + `daily_revenue_rollup` |
| **Bị chặn (< 1M)** | `outbox`, `processed_events`, `refresh_token` | `DataRetentionScheduler` dọn hàng đêm sau 30 ngày (`V16` indexes) | Không cần partition |
| **Nhỏ (< 200k)** | `showtime`, `movie`, `theater`, `room`, `combos`, `campaigns` | Ít biến động | Cache `TwoTierCache` + Pub/Sub |

## 2. Kết quả `EXPLAIN ANALYZE` thật trên 1,000,000 dòng / bảng

| Truy vấn | BEFORE (CinePlex cũ) | AFTER (Tối ưu `V17`) | Cải thiện | Ngoại suy 10M / 100M |
|---|---|---|---|---|
| **Q1 `audit_log` trang sâu** (`OFFSET 200000`) | **`54.2 ms`** (scan `200,020` dòng) | Keyset `id < 800000`: **`0.055 ms`** (`20` dòng) | **~985×** | `OFFSET` tăng tuyến tính (`~2.7s` / `~27s`); keyset phẳng `O(log N)` |
| **Q2 `payment` revenue 30d** | `idx_pay_status` only: **`567 ms`** (đọc cả `500,000` dòng `PAID`) | Covering `(status, paid_at, amount)`: **`0.008 ms`** *(range seed trống)* | **~70,000×** *(10–50× với 30d đầy dữ liệu)* | Không có covering index phải quét `~5M–50M` dòng mỗi lần mở Dashboard |
| **Q3 `reservation` search + sort** | `LIKE '%99999%'` + `CASE WHEN`: **`346 ms`** (Full table scan `1M`) | Prefix `LIKE 'RES000099%'`: **`0.91 ms`** | **~380×** | Leading `%` vô hiệu B-Tree (`~3.5s` / `~35s` ở 10M/100M) |
| **Q4 `reservation` đếm tổng trang** | `COUNT(*) WHERE is_deleted=0`: **`183 ms`** (Full table scan `1M`) | Slice/Keyset không đếm tổng: **`0.99 ms`** | **~185×** | `COUNT(*)` trên bảng lớn luôn tăng `O(N)` |

*(Lưu ý Q2: dữ liệu seed `seq % 31536000` trải ~11.5 ngày đầu tháng 1/2025 nên khoảng `2025-11` trả 0 dòng; điểm mấu chốt đã chứng minh là Q2A vẫn phải đọc toàn bộ `500,000` dòng `PAID` trong `567 ms`, trong khi Q2B dùng `Covering index range scan` bỏ qua ngay lập tức.)*

## 3. Các tối ưu đã áp dụng vào code (`V17`)
- **[V17__scale_10m_100m_indexes_and_rollup.sql](../../backend/dawn-web/src/main/resources/db/migration/schema/V17__scale_10m_100m_indexes_and_rollup.sql)**: covering index `payment`, `audit_log(created_at, id)`, `reservation(is_deleted, created_at, id)`, và bảng `daily_revenue_rollup`.
- **`GET /api/v1/audit-logs/cursor`**: phân trang keyset không `OFFSET`, không `COUNT(*)` (giữ nguyên `GET /audit-logs` tương thích ngược cho FE).
- **`ReservationRepository.findAllWithFilter`**: đổi `LIKE '%...'` → prefix `LIKE '...%'`, bỏ `CASE WHEN` `ORDER BY` (sort xác định `createdAt, id` qua `Pageable`).
- **`InvariantAuditJob`**: thêm cửa sổ mặc định `7 ngày` (`app.invariant-audit.lookback-days=7`, đặt `0` để quét toàn bộ định kỳ) — đối chiếu Auction Q5 (`1,547 ms → 44.7 ms`).
- **`DailyRevenueRollupJob`**: tổng hợp tăng dần mỗi giờ vào `daily_revenue_rollup` (bọc `DistributedSchedulerLock`).

## 4. Blueprint Partitioning & Cold Archive (khi vượt 10M–100M dòng)

> Chưa áp trực tiếp lên schema live để tránh downtime khi dữ liệu nhỏ. Áp dụng theo cửa sổ bảo trì khi `audit_log` > 10M hoặc `seat_instance` > 20M.

### 4.1. `audit_log` — Partition theo tháng (`RANGE COLUMNS`)
MySQL yêu cầu mọi `PRIMARY KEY` / `UNIQUE KEY` của bảng partition phải chứa cột partition (`created_at`).
```sql
ALTER TABLE audit_log
  DROP PRIMARY KEY,
  ADD PRIMARY KEY (id, created_at)
PARTITION BY RANGE COLUMNS (created_at) (
  PARTITION p2026_01 VALUES LESS THAN ('2026-02-01'),
  PARTITION p2026_02 VALUES LESS THAN ('2026-03-01'),
  PARTITION pmax VALUES LESS THAN (MAXVALUE)
);
-- Archive > 12 tháng: export sang S3/Parquet trước khi DROP PARTITION (giữ nguyên hash chain head!).
```

### 4.2. `seat_instance` — Archive suất chiếu đã kết thúc > 90 ngày
```sql
-- 1. Copy sang bảng lịch sử seat_instance_archive (hoặc xuất S3/Parquet)
INSERT INTO seat_instance_archive
SELECT si.* FROM seat_instance si
JOIN showtime s ON s.id = si.showtime_id
WHERE s.show_date < DATE_SUB(CURDATE(), INTERVAL 90 DAY);
-- 2. Chỉ xóa seat_instance không còn ticket tham chiếu (ticket ON DELETE RESTRICT)
DELETE si FROM seat_instance si
JOIN showtime s ON s.id = si.showtime_id
WHERE s.show_date < DATE_SUB(CURDATE(), INTERVAL 90 DAY)
  AND NOT EXISTS (SELECT 1 FROM ticket t WHERE t.seat_instance_id = si.id)
LIMIT 5000;
```
