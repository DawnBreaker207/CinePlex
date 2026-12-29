# ADR: Thiết kế Database Cho Mốc 10M – 100M (`V18`)

| Mục | Nội dung |
|---|---|
| Trạng thái | **Accepted & Applied (`V18`)** |
| Ngày | 2026-12-29 |
| Liên quan | [scale-10m-100m-benchmark-and-partitioning.md](../operations/scale-10m-100m-benchmark-and-partitioning.md) |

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
- Khi `audit_log` > 10M hoặc `seat_instance` > 20M: bật `RANGE COLUMNS (created_at)` / archive theo blueprint tại [scale-10m-100m-benchmark-and-partitioning.md](../operations/scale-10m-100m-benchmark-and-partitioning.md).
- Sau khi toàn bộ code đọc/ghi `payment` chuyển sang `reservation_id`, có thể thêm `NOT NULL` + `FK fk_payment_reservation`.
