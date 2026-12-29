# Kiến trúc Lưu trữ Lâu dài (Hot / Warm / Cold Archive — 5 đến 10 năm)

| Mục | Nội dung |
|---|---|
| Tài liệu | `docs/architecture/adr/adr-002-long-term-storage-and-archival.md` |
| Ngày | 2026-12-29 |
| Liên quan | [adr-001-db-scale-redesign-100m.md](./adr-001-db-scale-redesign-100m.md), [archive-cold-export.ps1](../../../infra/scripts/archive-cold-export.ps1) |

## 1. Kiến trúc 4 tầng lưu trữ (Hot / Warm / Cold / Backup-PITR)

```mermaid
flowchart LR
  OLTP[(Hot: MySQL 8.4 SSD<br/>0 - 12 thang)] -->|Read Replica / Partition| WARM[(Warm: MySQL Partitioned<br/>1 - 3 nam)]
  WARM -->|Monthly Export + Verify SHA-256| COLD[(Cold Archive: S3 / SeaweedFS<br/>Parquet/JSONL.gz, 3 - 10 nam)]
  OLTP -->|Daily Snapshot + Binlog Stream| PITR[(Backup & PITR: S3<br/>Khoi phuc theo giay)]
```

| Tầng | Thời gian giữ | Hạ tầng | Mục đích |
|---|---|---|---|
| **Hot** | `0 – 12 tháng` | MySQL 8.4 Primary SSD | Đặt vé OLTP, tra cứu vé gần đây, hoàn tiền, `daily_revenue_rollup` |
| **Warm** | `1 – 3 năm` | MySQL Partitioned / Read Replica | Báo cáo nhiều năm, lịch sử khách hàng, huấn luyện AI/ML |
| **Cold (Legal Archive)** | `3 – 10 năm` | S3 / SeaweedFS (`Parquet Zstd` hoặc `JSONL.gz` + `manifest.sha256`) | Lưu chứng từ kế toán/thuế theo Luật Kế toán VN (5–10 năm) & `audit_log` hash chain |
| **Backup & PITR** | `30 – 90 ngày` (daily + binlog) | S3 Bucket riêng | Phục hồi thảm họa / khôi phục nhầm thao tác theo từng giây |

---

## 2. Ma trận vòng đời cho 37 bảng CinePlex

| Nhóm dữ liệu | Bảng | Chính sách |
|---|---|---|
| **Chứng từ tài chính & Audit (5–10 năm)** | `reservation (CONFIRMED/REFUNDED)`, `ticket`, `payment` *(đã scrub JSON sau 90d)*, `combo_orders`, `combo_order_items`, `reservation_combos`, `daily_revenue_rollup`, `audit_log` | Giữ 1–3 năm trên MySQL, sau đó export theo tháng sang Cold Archive + kiểm SHA-256 rồi mới dọn/drop partition |
| **Rác vận hành & trạng thái tạm (`DataRetentionScheduler`)** | `seat_instance (AVAILABLE)` (> 7d), `outbox (SENT)` / `processed_events` / `refresh_token` (> 30d), `reservation (EXPIRED/CANCELED)` / `user_voucher` chưa dùng / `payment.gateway_response` & `seat_snapshot` (> 90d) | Dọn hàng đêm theo chunk `500` dòng (không cần đưa lên Cold Archive) |
| **Danh mục & Cấu hình (giữ vĩnh viễn trên MySQL)** | `movie`, `theater`, `room`, `seat_template`, `combos`, `campaigns`, `vouchers`, `pricing_rules`, `seat_base_prices`, `users`, `roles`, `admin_permissions`, `jwk_keys` | Dung lượng nhỏ (< 100 MB), dùng soft-delete (`is_active = false` / `ARCHIVED`) |

---

## 3. Nguyên tắc Immutable Snapshot (Chứng từ tự đứng độc lập 10 năm)

Không để chứng từ lịch sử bị hỏng khi bảng master (`movie`, `theater`, `room`, `seat_template`) đổi tên hoặc ngừng hoạt động:
- **Đã có sẵn trong OLTP (`V5` + `V18`):** `ticket.price`, `ticket.seat_label`, `reservation.total_amount`, `reservation.combo_amount`, `reservation.discount_amount`, `reservation_combos.unit_price`.
- **Khi export sang Cold Archive ([archive-cold-export.ps1](../../../infra/scripts/archive-cold-export.ps1)):** denormalize kèm `movie_title`, `theater_name`, `room_name`, `show_date`, `show_time` vào bản ghi xuất ra để đọc độc lập mà không cần `JOIN` lại bảng master sau 5–10 năm.

---

## 4. Luồng Archive → Verify → Drop Partition → Restore

1. **Export theo tháng (`YYYY-MM`):** xuất `audit_log` và chứng từ tài chính (`reservation` + `ticket` + `payment` + snapshot `movie/theater/room`) thành file nén + `manifest.sha256` & `manifest.json`.
2. **Bảo toàn SHA-256 Chain của `audit_log`:** trước khi `DROP PARTITION pYYYY_MM`, ghi lại `min_id`, `max_id`, `row_count`, `first_prev_hash`, và **`last_entry_hash`** vào `manifest.json` (và checkpoint lưu bền). Khi `AuditLogService.verifyChain()` kiểm tra dữ liệu nóng trên MySQL, điểm nối đầu bảng nóng khớp với `last_entry_hash` của tháng vừa archive.
3. **Upload & Verify trước khi xóa:** đẩy lên SeaweedFS/S3, chạy lại `-VerifyOnly` kiểm checksum 100% khớp mới phép `DROP PARTITION`.
4. **Tra cứu lại vé cũ (> 1–3 năm):** mặc định UI/API chỉ đọc 1 năm từ MySQL để giữ query `< 10 ms`; khi CSKH hoặc người dùng cần tra cứu lịch sử cũ hơn, truy vấn trực tiếp file archive theo `year/month` (hoặc DuckDB / Athena đọc Parquet trên S3).
