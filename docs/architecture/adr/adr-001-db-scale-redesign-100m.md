# ADR: Thiết kế Database Cho Mốc 10M – 100M (`V18`)

| Mục | Nội dung |
|---|---|
| Trạng thái | **Accepted & Applied (`V18`)** |
| Ngày | 2026-12-29 |
| Liên quan | [scale-10m-100m-benchmark-and-partitioning.md](../../operations/scale-10m-100m-benchmark-and-partitioning.md) |

## 1. Bối cảnh
Khi `reservation` đạt mốc **10M – 100M dòng**, hệ thống đối mặt với:
- **`seat_instance`**: ~`5 × R` (**50M – 500M dòng** — nhiều dòng nhất toàn DB).
- **`audit_log`**: ~`4.5 × R` (**45M – 450M dòng**, **~180–270 GB** — tốn đĩa/RAM nhất do giữ vĩnh viễn).
- **`ticket`**: ~`2.2 × R` (**22M – 220M dòng**).
- **`payment`**: ~`1.3 × R` (**13M – 130M dòng**).

Rà soát schema `V1..V17` phát hiện **7 vấn đề kiến trúc DB** ngăn cản scale dài hạn:

| # | Vấn đề gốc (`V1..V17`) | Rủi ro ở 10M – 100M | Giải pháp đã áp dụng (`V18`) |
|---|---|---|---|
| 1 | `ticket` thiếu snapshot `seat_label` | Không thể archive `seat_instance` cũ mà vẫn biết khách ngồi ghế nào | Thêm `ticket.seat_label VARCHAR(16)` + backfill + ghi snapshot khi tạo vé mới |
| 2 | `payment` chỉ JOIN qua `VARCHAR(20) reservation_code`, lệch `DECIMAL(10,2)` | Tốn CPU/RAM index gấp 2–3×, trần 100M VND/đơn (lệch `combo_orders DECIMAL(12,2)`) | Thêm `payment.reservation_id BIGINT` + index + backfill; nâng `amount`/`total_amount` lên `DECIMAL(12,2)` |
| 3 | `seat_instance` thiếu `show_date` + FK `ON DELETE CASCADE` | Không partition pruning trực tiếp; xóa cứng `room`/`seat_template` có thể cascade khóa hàng triệu dòng | Thêm `seat_instance.show_date` + index + backfill; đổi 2 FK sang **`ON DELETE RESTRICT`** |
| 4 | `audit_log` PK chỉ có `(id)`, dư `idx_audit_status` (cardinality thấp) | Chặn MySQL `RANGE COLUMNS (created_at)` partitioning; write amplification | Đổi PK thành **`PRIMARY KEY (id, created_at)`**; xóa `idx_audit_status` & `idx_audit_created` |
| 5 | 5 index thừa còn sót từ `V5/V6` | Write amplification & lãng phí InnoDB buffer pool | Đã xóa `idx_reservation_status`, `idx_reservation_user_id`, `idx_payment_status`, `idx_audit_created`, `idx_audit_status` |
| 6 | Trộn `ENUM` & `TIMESTAMP` với `VARCHAR` & `DATETIME` | `ENUM` gây metadata lock / rebuild ở 100M dòng; `TIMESTAMP` chạm giới hạn 2038 | Chuẩn hóa `reservation`, `payment`, `seat_instance` sang `VARCHAR(24)` (giữ nguyên `CHECK`); chuẩn hóa `TIMESTAMP` → `DATETIME` |
| 7 | `DashboardRepository` JOIN 5 bảng raw | Chậm dần theo `O(N)` khi `payment` đạt 13M–130M dòng | Đấu nối đọc lịch sử (`< today`) từ `daily_revenue_rollup` + raw `payment`/`ticket` cho hôm nay |

## 2. Lưu ý khi vận hành tiếp theo
- Khi chạy **production** có dữ liệu lớn (> 5M dòng), **không** chạy `V18` trực tiếp trong giờ cao điểm — dùng **`gh-ost` / `pt-online-schema-change`** cho `ALTER TABLE` lớn.
- Khi `audit_log` > 10M hoặc `seat_instance` > 20M: bật `RANGE COLUMNS (created_at)` / archive theo blueprint tại [scale-10m-100m-benchmark-and-partitioning.md](../../operations/scale-10m-100m-benchmark-and-partitioning.md).
- Sau khi toàn bộ code đọc/ghi `payment` chuyển sang `reservation_id`, có thể thêm `NOT NULL` + `FK fk_payment_reservation`.

## 3. Cắt fan-out thừa: `audit_log` & thiết kế tương lai `sparse seat_instance`

### 3.1. Đã cắt `OUTBOX_PUBLISHED` khỏi `audit_log`
- `OutboxBatchProcessor` trước đó ghi 1 dòng `audit_log` append-only vĩnh viễn cho **mỗi** message outbox gửi thành công (`OUTBOX_PUBLISHED`), gây dư ~20–40% dung lượng `audit_log` (trong khi trạng thái `SENT` đã tồn tại trong bảng `outbox` 30 ngày).
- Hiện chỉ ghi `OUTBOX_FAILED` (sự kiện cần điều tra/cảnh báo) + các sự kiện nghiệp vụ/tiền bạc/bảo mật.

### 3.2. Phương án `sparse seat_instance` (chỉ áp dụng khi > 50M dòng)
- **Hiện tại (eager):** tạo sẵn `140` dòng `seat_instance` ngay khi Admin tạo 1 suất chiếu. Đơn giản, query nhanh, ổn định tới ~`50M` dòng (`R ≈ 10M`).
- **Tương lai (sparse, khi vượt 50M–100M dòng hoặc nhiều suất vắng):**
  1. Không pre-insert `seat_instance` khi tạo suất chiếu; **chỉ INSERT dòng `seat_instance`** khi ghế đầu tiên được giữ/mua (dựa vào `UNIQUE KEY uk_seat_showtime (showtime_id, seat_template_id)` chống race).
  2. `SeatReadQueryService.findSeatsFast(showtimeId)` đổi hướng join thành:
     `FROM seat_template st JOIN showtime s ON s.room_id = st.room_id LEFT JOIN seat_instance si ON si.showtime_id = s.id AND si.seat_template_id = st.id`.
  3. Ghế không có dòng `si` mặc định hiểu là `AVAILABLE` với giá tính từ `seat_base_prices` + `pricing_rules` (cache `TwoTierCache`).
  4. **Lợi ích:** cắt `~50–70%` tổng số dòng và dung lượng `seat_instance` ở các suất tỷ lệ lấp đầy thấp; **Đánh đổi:** chuyển tranh chấp ghế từ `UPDATE` sang `INSERT ... ON DUPLICATE KEY` / `DataIntegrityViolationException`, cần test đua `SeatHoldLuaRaceIT` + DB race trước khi chuyển đổi.

## 4. Chính sách chống phình dữ liệu (DB Anti-Bloat Checklist — 6 nguyên tắc review PR)

1. **Dọn ghế `AVAILABLE` quá hạn (`DataRetentionScheduler`)**: xóa theo lô `seat_instance` với `status='AVAILABLE'`, `show_date < today - 7d`, và `NOT EXISTS ticket` — cắt ~55% bảng nhiều dòng nhất mà không cần đổi sang kiến trúc sparse.
2. **Làm sạch payload đối soát cũ (`SET NULL`)**: sau `90 ngày` (qua hạn tra soát ngân hàng), đặt `payment.gateway_response = NULL` và `payment.seat_snapshot = NULL` — giữ nguyên bản ghi tài chính nhưng chặn phình 100+ GB JSON/TEXT.
3. **Kỷ luật `audit_log`**: không ghi log kỹ thuật tần suất cao (`OUTBOX_PUBLISHED`), chỉ lưu diff field thay vì full entity JSON, partition theo tháng + export Parquet lên S3/SeaweedFS khi > 12 tháng.
4. **Kỷ luật Secondary Index (InnoDB)**: bảng Tầng 1 (> 10M dòng) tối đa 2–4 secondary index đã chứng minh qua `EXPLAIN`; cấm index đơn lẻ độ phân biệt thấp (vì mọi secondary index InnoDB đều sao chép PK).
5. **TTL cho trạng thái tạm**: dọn theo lô `outbox(SENT)`, `processed_events`, `refresh_token` (> 30d), `reservation(EXPIRED/CANCELED)` và `user_voucher(AVAILABLE/EXPIRED)` chưa dùng (> 90d).
6. **Kích thước kiểu dữ liệu & Media**: không lạm dụng `VARCHAR(255)` cho mã/ID có index; giữ tuyệt đối ảnh/tệp ở S3/SeaweedFS, không lưu BLOB/base64 trong DB.
