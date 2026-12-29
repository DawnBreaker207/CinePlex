# Kế hoạch Mở rộng: Campaign Dịp Lễ & Dynamic Pricing Rules

> Tham khảo từ mô hình thực tế đã kiểm chứng ở `D:\Code\Go` (`PLAN_CAMPAIGN.md`, `features/campaign/`, `features/pricing/`).
> **Trạng thái:** Design ready — triển khai trên **branch riêng** sau khi đóng nhánh `feat/modular-monolith`.

---

## 1. Mục tiêu
1. **Campaign dịp lễ (Tết / 8-3 / 2-9 / Noel):** gom Voucher + Bài đăng khuyến mãi (và Combo sau khi mở lại `BR-12`) dưới 1 khung giờ chung toàn rạp, có giới hạn `per_user_limit` chống ôm quota.
2. **Dynamic Pricing Rules:** thay vì sửa giá cứng từng suất chiếu thủ công, cấu hình **giá cơ bản theo loại ghế** (`STANDARD`, `VIP`, `COUPLE`, `WHEELCHAIR`) + **rule cộng/trừ ưu tiên** theo thứ trong tuần, khung giờ, hoặc ngày cụ thể kèm API preview `GET /api/v1/pricing/quote?showtimeId=`.

---

## 2. Schema (Flyway migration tiếp theo sau `V9`)

```sql
-- V10__campaigns_and_dynamic_pricing.sql (draft)
CREATE TABLE `campaigns` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(255) NOT NULL,
  `description` text,
  `starts_at` datetime NOT NULL,
  `ends_at` datetime NOT NULL,
  `active` tinyint(1) NOT NULL DEFAULT 0,
  `per_user_limit` int NOT NULL DEFAULT 1,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  CONSTRAINT `ck_campaign_window` CHECK (`ends_at` > `starts_at`)
);

ALTER TABLE `voucher` ADD COLUMN `campaign_id` bigint DEFAULT NULL;

CREATE TABLE `campaign_articles` (
  `campaign_id` bigint NOT NULL,
  `article_id` bigint NOT NULL,
  PRIMARY KEY (`campaign_id`, `article_id`)
);

CREATE TABLE `seat_base_prices` (
  `seat_type` varchar(32) NOT NULL,
  `price` decimal(12,2) NOT NULL,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`seat_type`)
);

CREATE TABLE `pricing_rules` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(255) NOT NULL,
  `day_of_week` tinyint DEFAULT NULL,     -- 1=Mon..7=Sun, NULL=mọi ngày
  `start_time` time DEFAULT NULL,
  `end_time` time DEFAULT NULL,
  `specific_date` date DEFAULT NULL,      -- Ưu tiên ngày lễ cụ thể
  `adjust_kind` enum('PERCENT','FIXED') NOT NULL,
  `adjust_value` decimal(12,2) NOT NULL,  -- Có dấu (vd: -20000 cho Happy Day, +20% lễ)
  `priority` int NOT NULL DEFAULT 100,
  `active` tinyint(1) NOT NULL DEFAULT 1,
  PRIMARY KEY (`id`)
);
```

> Lưu ý: Tôn trọng `BR-12` — chưa gắn bảng `campaign_combos` bắt buộc ở v1; chừa sẵn extension point khi mở lại Combo.

---

## 3. Ranh giới Module (`ModularArchitectureTest`)
- **Campaign:** đặt trong `dawn-catalog` (cùng `Voucher` & `Article`), expose `CampaignModuleApi` nếu `dawn-booking` cần kiểm tra khung giờ campaign.
- **Pricing Rules:** đặt trong `dawn-cinema` (cùng `Showtime` & `SeatInstance`), expose `PricingModuleApi.quote(showtimeId)` để `dawn-booking` snapshot giá chính xác lúc `HOLD` (`I2` — không tin giá từ client!).
- **Maker-checker & Audit:** mọi thao tác tạo/sửa/bật/tắt `campaigns` và `pricing_rules` ghi `audit_log` (`oldValue`/`newValue` để xem ngay trên **Audit Diff Drawer**!).

---

## 4. API & Frontend
- **Backend APIs:**
  - Admin (`MANAGER` / `ADMIN` / `OWNER`): `GET/POST/PUT/DELETE /api/v1/admin/campaigns`, `GET/POST/PUT/DELETE /api/v1/admin/pricing-rules`, `PUT /api/v1/admin/pricing/base`.
  - Public: `GET /api/v1/campaigns` (chỉ active trong window), `GET /api/v1/pricing/quote?showtimeId=`.
- **Frontend:**
  - Admin: `/admin/campaigns` (table + form modal + link vouchers/articles), `/admin/pricing` (bảng base price + rule list + live quote preview).
  - Client: gắn section Campaign nổi bật trên `/promotion`, hiển thị breakdown phụ thu/giảm giá trên màn chọn ghế.

---

## 5. Gate kiểm chứng trên branch riêng
- Test concurrency: 2 request cuối cùng cùng apply voucher campaign → đúng 1 thắng, `removeVoucher` hoàn lượt.
- Test snapshot: đổi `pricing_rules` sau khi khách đã `PAID` không làm thay đổi `ticket.price` đã chốt.
- Pass `ModularArchitectureTest`, `OpenApiContractSnapshotTest`, `ng lint`, `ng build`, Karma, và Playwright Light/Dark `1440px`/`375px`.
