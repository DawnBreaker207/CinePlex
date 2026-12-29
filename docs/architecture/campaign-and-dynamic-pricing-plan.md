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

---

## 6. Ma trận đối chiếu tính năng (`D:\Code\Go` & `D:\Code\DotNet-Cinema`)

> **Cập nhật:** 2026-12-29 — đối chiếu từ **code thật** (`router.go`, migrations `000001..000012` ở `D:\Code\Go`; `Controllers/Api/*` ở `D:\Code\DotNet-Cinema`) và hiện trạng `CinePlex` trên nhánh `feat/modular-monolith`. Đây là **Post-Branch Backlog**; nghiệp vụ tương ứng xem [user-story.md](../business/user-story.md) §5 (`BL-01`..`BL-14`).

### 6.1. Nhóm A — Có thật trong code `D:\Code\Go` & `D:\Code\DotNet-Cinema` (Ưu tiên P1/P2/P3)

| Mã | Ưu tiên | Hạng mục | Bằng chứng ở dự án tham chiếu | Hiện trạng thật ở CinePlex | Checklist ngắn |
| --- | --- | --- | --- | --- | --- |
| `BL-01` | **P1** | **Combo bắp nước trọn vòng** (Admin CRUD, Client checkout, Bán quầy, Hàng đợi phát bắp `collect`) | `Go`: `000006_combo`, `000011_combo_counter`, `/admin/concessions`, `/staff/combo-orders`, `/staff/combo-orders/pending`, `POST .../collect`. `DotNet-Cinema`: `ComboController.cs` cùng bộ endpoint. | **Đã có API lõi** ở `dawn-booking/.../ComboController.java` (`GET /combos`, `GET/PUT /reservation/{code}/combos`). **Thiếu:** Admin CRUD, bán combo tại quầy, hàng đợi phát bắp, UI chọn combo (đang ẩn theo `BR-12`). | - [ ] CRUD Admin `/api/v1/admin/combos` + màn `/admin/combos`<br>- [ ] Bán combo tại quầy + trạng thái `COLLECTED` + hàng đợi phát bắp<br>- [ ] Mở lại bước Combo client và đảm bảo `BR-12` (server tính tiền) |
| `BL-02` | **P1** | **Xác nhận giao vé giấy (`collect`), tra đơn theo mã vé & báo cáo quầy trong ngày** | `Go`: `000012_booking_collect`, `POST /staff/orders/:id/collect`, `GET /staff/tickets/:code/order`, `GET /staff/boxoffice/day`. `DotNet-Cinema`: `StaffController.cs` khớp 1:1. | Đã có `counter-sale`, `checkin`, `TicketPrintSlipComponent`, `/admin/customers`. **Thiếu:** cột/trạng thái `collected_at` tách với `checked_in`, tra đơn theo mã vé lẻ, tóm tắt doanh thu quầy trong ngày. | - [ ] Flyway thêm `collected_at` + endpoint `POST .../collect`<br>- [ ] Endpoint tra đơn theo mã vé lẻ cho POS/Check-in<br>- [ ] Panel doanh thu quầy trong ngày (`CASH`/`CARD`/online) |
| `BL-03` | **P2** | **Campaign dịp lễ** (gom voucher + combo + bài đăng, `per_user_limit`) | `Go`: `000009_promo`, `campaign_service.go`, `/admin/campaigns/*`, `/campaigns`. `DotNet-Cinema`: `CampaignController.cs`. | Chưa có code — đã thiết kế sẵn tại **§1–§5** của tài liệu này (`dawn-catalog`). | - [ ] Flyway bảng `campaigns`, `campaign_articles`, `voucher.campaign_id`<br>- [ ] Chống ôm quota theo user (atomic CAS + `removeVoucher` hoàn lượt)<br>- [ ] Màn `/admin/campaigns` + gắn section ở `/promotion` |
| `BL-04` | **P2** | **Dynamic Pricing Rules** (giá cơ bản theo loại ghế + rule cộng/trừ + preview `quote`) | `Go`: `000010_pricing`, `pricing_service.go`, `/admin/pricing/*`, `/pricing`, `/pricing/quote`. `DotNet-Cinema`: `PricingController.cs`. | Chưa có code — đã thiết kế sẵn tại **§1–§5** của tài liệu này (`dawn-cinema`). | - [ ] Flyway `seat_base_prices` + `pricing_rules`<br>- [ ] `PricingModuleApi.quote(showtimeId)` snapshot giá lúc `HOLD` (`I2`)<br>- [ ] Màn `/admin/pricing` + preview breakdown |
| `BL-05` | **P2** | **Đổi mật khẩu trực tiếp & Lịch sử giao dịch thanh toán** | `Go` & `DotNet-Cinema`: `PUT /users/me/password`, `GET /users/me/transactions`. | `AuthController` mới có `forgot-password`/`reset-password`, `sessions` — **chưa có** đổi MK khi đang đăng nhập. `PaymentController` chưa có endpoint lịch sử attempt cho chính user. | - [ ] `PUT /api/v1/auth/password` + revoke sessions khác (`I1`)<br>- [ ] `GET /api/v1/payment/me/transactions`<br>- [ ] Gắn vào tab trong `/profile` |
| `BL-06` | **P2** | **Nghị định 13/2023 & tùy chọn thông báo** (`terms-accept`, tự xóa ẩn danh hóa, `notification-preferences`) | `Go` & `DotNet-Cinema`: `POST /auth/terms-accept`, `DELETE /users/me`, `000008_notification_preferences`. | `UserController` chưa có `DELETE /user/me` (ẩn danh hóa) hay `notification-preferences`; `AuthController` chưa có lưu `terms_version`. | - [ ] Lưu `terms_version` + `terms_accepted_at` khi đăng ký<br>- [ ] `DELETE /api/v1/user/me` (chặn nếu còn đơn `PENDING`/nhân sự, ẩn danh PII, revoke token)<br>- [ ] Bảng `notification_preferences` + UI `/profile` |
| `BL-07` | **P3** | **Editor phòng chiếu & sơ đồ ghế nâng cao** (templates, clone, thêm/xóa hàng-cột, `merge`/`split` ghế đôi) | `Go`: `/admin/hall-templates`, `/clone`, `/seats/{rows,columns,merge}`. `DotNet-Cinema`: có thêm **`POST .../seats/split`**. | `RoomController` có CRUD cơ bản (`GET/POST/PUT/DELETE`); `SeatLayoutController` có `GET/POST/PUT/DELETE /{roomId}/seats` và `PUT /{roomId}/layout`. **Thiếu:** template mẫu, clone, thao tác hàng/cột nhanh, `merge`/`split`. | - [ ] Endpoint `templates` + `clone` phòng<br>- [ ] API `merge` 2 ghế đơn → `COUPLE` & `split` ngược lại<br>- [ ] Bổ sung action hàng/cột trên `/admin/theater/:theaterId/rooms` |

### 6.2. Nhóm B — Chỉ có trong tài liệu `D:\Code\Go\SRS_SUPPLEMENT.md` (Backlog tham khảo)

Các hạng mục dưới đây **không có route** trong `router.go` hiện tại của `D:\Code\Go` hay `DotNet-Cinema`; ghi lại làm backlog dài hạn (`BL-08`..`BL-14`):
- `BL-08` **Loyalty** (tích điểm / đổi thưởng, cần nối `RefundPoints` khi hoàn tiền).
- `BL-09` **Membership** (gói hội viên trả phí, kỳ hạn cố định, cổng thanh toán online nếu bán online).
- `BL-10` **Virtual Queue** (Redis sorted set fail-open, bật thủ công hoặc theo traffic).
- `BL-11` **Waitlist** (FIFO khi hold hết hạn giải phóng ghế).
- `BL-12` **Gợi ý ghế liền kề & cảnh báo ghế lẻ** (`GET .../seats/suggest`).
- `BL-13` **Ledger thống nhất** (`ledger_entries` — ưu tiên trước khi có thêm nguồn tiền thứ 5 như Gift card).
- `BL-14` **Hóa đơn điện tử VAT** (NĐ 123/2020, TT 78/2021 — PDF/XML, hóa đơn điều chỉnh khi hoàn tiền).
- Ghi chú về **Multi-branch**: `CinePlex` đã có cấu trúc `Theater` → `Room` → `Showtime` (đa cụm rạp).

### 6.3. Nhóm C — Thế mạnh CinePlex đang vượt trội hơn `D:\Code\Go` & `D:\Code\DotNet-Cinema`

- **Auth & Security (`I1`):** RS256 JWKS (`/.well-known/jwks.json`), TOTP MFA (RFC 6238), `LoginLockoutService` khóa kép Account + IP, RBAC 5 role + `PermissionKey` + maker-checker.
- **Thanh toán (`I2`):** Tích hợp **VNPay, MoMo, VietQR EMVCo** (+ webhook HMAC-SHA256 + single-use nonce), quy trình hoàn tiền **2 bước** (`/admin/refund`).
- **AI & Analytics (`dawn-ai`):** Chatbot Read-Only (`<untrusted_data>`, PII mask), AI Insights, dự báo & anomaly detection.
- **Audit Integrity (`I4`):** Chuỗi hash SHA-256 append-only (`GET /api/v1/audit-logs/verify`) + Audit Diff Drawer.
- **Kiến trúc:** 10 module Maven `dawn-*` enforce bởi ArchUnit (`ModularArchitectureTest`) + OpenAPI snapshot test + Multi-theater.

### 6.4. Thứ tự đề xuất triển khai (Post-Branch Backlog)

1. **Đợt 1 (P1 — khép vòng bán hàng & quầy):** `BL-01` (Combo trọn vòng, nối trên `ComboController.java` có sẵn) + `BL-02` (xác nhận giao vé `collect`, tra đơn theo mã vé).
2. **Đợt 2 (P2 — doanh thu & giá):** `BL-03` (Campaign) + `BL-04` (Dynamic Pricing Rules) trên branch riêng, bám thiết kế §1–§5 + bất biến `I2`/`I4`.
3. **Đợt 3 (P2 — tài khoản & pháp lý):** `BL-05` (đổi MK + lịch sử GD) + `BL-06` (NĐ 13/2023 + notification prefs).
4. **Đợt 4 (P3 — nâng cấp công cụ vận hành):** `BL-07` (templates/clone/merge/split ghế) và cân nhắc Nhóm B khi có nhu cầu thật.

---

## 7. Bài học kỹ thuật mở rộng từ các dự án tham chiếu khác

> **Cập nhật:** 2026-12-29 — khảo sát chỉ-đọc `D:\Code\Fraud-Detection`, `D:\Code\Realtime`, `D:\Code\Redis`, `D:\Code\Go-Devops`, `D:\Code\DotNet-Cinema`, và phần phi-SaaS của `D:\Code\Auction`. Chỉ ghi nhận các điểm **bổ sung mới** so với năng lực hiện có của CinePlex (không viết code trong đợt này).

### 7.1. Chống gian lận & phe vé (`D:\Code\Fraud-Detection`)
- [ ] **Rule Engine cấu hình động trong DB** (`FraudRule` + `RuleConfig`): chuyển dần ngưỡng chặn/cảnh báo phe vé (số đơn hủy liên tiếp, số lần thử voucher sai, tần suất giữ ghế) từ hardcode sang bảng cấu hình có audit trail.
- [ ] **Decision Engine 4 bậc** (`APPROVE` → `FLAGGED` → `SOFT_BLOCK` → `HARD_BLOCK`): thay vì chỉ chặn/cho qua nhị phân, gắn cờ rủi ro trung bình lên `/admin/ai-insights` để nhân viên rà soát trước khi khóa cứng.
- [ ] **Risk Profile tích lũy & AI Explainability**: job định kỳ cập nhật hồ sơ rủi ro theo tài khoản (`RefreshRiskProfileTasklet` pattern) và gắn lý do giải thích từng cảnh báo (`reasons[]` → đọc tự nhiên qua `dawn-ai` read-only).

### 7.2. Realtime, backpressure & Redis (`D:\Code\Realtime`, `D:\Code\Redis`)
- [ ] **Bounded buffer + HTTP `429` backpressure** (`tryAdd` thay vì queue vô hạn): áp cho các luồng batch/ingest có thể bùng tải để tránh OOM trước khi chạm DB.
- [ ] **Java 21 Virtual Threads** cho tác vụ drain I/O/batch (gửi email/outbox/analytics) nếu throughput pool hiện tại trở thành nút thắt.
- [ ] **Tư duy `Propagator` & kiểm tra "bị chạm"**: chỉ ghi/phát sự kiện thực sự làm đổi trạng thái (lọc read-only) và ưu tiên kiểm version/chạm khóa để tránh lỗi ABA.

### 7.3. CI/CD, container & rollback (`D:\Code\Go-Devops`)
- [ ] **Immutable `:sha` image + prod overlay rollback**: build một lần, gắn tag `:<commit-sha>` vào registry cục bộ, deploy theo `IMAGE_TAG` để rollback tức thì về SHA cũ mà không rebuild.
- [ ] **Pre-deploy env guard + retry healthcheck**: kiểm tra `.env` không rỗng/URL hợp lệ trước khi deploy và poll `/actuator/health` theo vòng lặp có giới hạn (vd `12 × 10s`) thay vì `sleep` cố định (an toàn khi Flyway migrate lần đầu).
- [ ] **Containerized test runner (`docker-compose.test.yml`)**: tùy chọn chạy lint/test trong container sạch có Postgres/MySQL/Redis/RabbitMQ giống hệt CI.

### 7.4. Motion, kỷ luật test & bảo mật biên (`D:\Code\DotNet-Cinema`)
- [ ] **Motion token parity test**: giữ đồng bộ token `--motion-*` (CSS) ↔ TS bằng unit test tự động; chỉ animate `transform`/`opacity`, tôn trọng `prefers-reduced-motion`, phạm vi hover qua `@media (hover: hover) and (pointer: fine)`, stagger tối đa 6 phần tử đầu.
- [ ] **Ma trận edge-case test đáng bổ sung** (từ `docs/TEST_CASES.md`):
  - Chặn mật khẩu **> 72 byte** (trần bcrypt).
  - Chặn URL ảnh kiểu `/media/../` và `javascript:`.
  - Test biên phân trang `page=-1`, `size=0`, `size=999`.
  - Mask email trong log (`n***@gmail.com`) và kiểm tra lỗi JSON hỏng không lộ tên class/tham số (`I4`).
  - Open-redirect guard cho `ReturnUrl` và `X-CSRF-TOKEN` cho mọi write dùng cookie.
  - Test fail-fast lúc khởi động liệt kê đủ các biến cấu hình bị thiếu.

### 7.5. Bài học thực chiến phi-SaaS (`D:\Code\Auction/docs`)
- [ ] **Keyset pagination (`after`)** cho bảng dài (`audit_log`, `reservation`) để tránh `LIMIT/OFFSET` chậm dần khi dữ liệu lớn.
- [ ] **Khớp `spring.servlet.multipart` với ngưỡng nghiệp vụ & Nginx**: tránh mặc định `1 MB` của Spring Boot chặn nhầm file upload trước ngưỡng `5–10 MB`.
- [ ] **Frontend hygiene & reliability**: cấm toast bừa từ `GlobalErrorHandler` cho lỗi vô hại (vd `NG0100`); hủy HTTP cũ trong `effect()` (`onCleanup`/`switchMap`); không dùng số liệu/độ trễ giả trên UI; tách bạch 4 trạng thái `Loading / Error / Empty / Data`.
- [ ] **Test & lint discipline**: thay `Thread.sleep` trong integration test bằng `Awaitility`; cân nhắc thêm luật ESLint chặn `text-[10px]`, mã màu hex cứng và margin âm trong `features/`.
- [ ] **Multi-node retry safety**: rà định kỳ mọi job retry đều bọc `DistributedSchedulerLock` (`I2`/`NFR-REL-04`) và giữ `flyway.validate-on-migrate: true` ở `prod`.

### 7.6. Concurrency, State Machine & Retry (`D:\Code\Warehouse`)
- [ ] **`StateMachineValidator` tập trung**: gom bảng chuyển trạng thái hợp lệ cho `Reservation`, `Payment`, `Showtime` và hoàn tiền vào một validator dùng chung (dễ unit test độc lập, tránh `if/else` rải rác).
- [ ] **DB `CHECK` constraint làm lưới an toàn cuối**: bổ sung/giữ ràng buộc không âm (vd tồn kho combo `BL-01`, lượt voucher `quantity_used <= quantity_total`) song song với `@Version`, `PESSIMISTIC_WRITE` và `FOR UPDATE SKIP LOCKED` (hữu ích khi làm `BL-12` gợi ý ghế liền kề / `BL-11` waitlist).
- [ ] **Retry có trần + rollback phần dở dang** (`BackorderRetryJob` pattern): thử lại tối đa 3 lần cho tác vụ tranh chấp/đối soát, cô lập lỗi từng đơn (try/catch per-order) và rollback sạch khóa từng phần nếu không đủ điều kiện.

> *Đã khảo sát nhanh và bỏ qua (không phát sinh pattern mới cho CinePlex): `D:\Code\AI-Agents` (FastAPI scraper), `D:\Code\be-template`, `D:\Code\fe-template`, `D:\Code\Spring-Showcase` (scaffold rỗng/mẫu), `D:\Code\umami` (repo bên thứ ba).*

---

## 8. Kiểm toán tính năng ngôn ngữ / framework & Design Patterns (2026-12-29)

> Đo trực tiếp trên codebase CinePlex sau đợt triển khai `feat/combo-counter-collect` (`bf4c8ff2`).

### 8.1. Java 21 & Spring Boot 3.5.3
- **Đã dùng tốt:** Virtual Threads (`spring.threads.virtual.enabled=true`), **`46`** `record` (`14` ở `dawn-booking`), **`32`** Sequenced Collections (`getFirst()`/`getLast()`), **`17`** pattern matching `instanceof`, **`19`** `RestClient` (`0` `RestTemplate`), **`3`** `@MockitoBean` (`0` `@MockBean`).
- **Chưa tận dụng / cơ hội nâng cấp:**
  - [ ] **`sealed` interface/class + exhaustive `switch`** (hiện `0` chỗ) — phù hợp cho kết quả `CheckIn`, `Refund`, `PaymentCallback`, `PricingAdjustment`.
  - [ ] **RFC 9457 `ProblemDetail`** (hiện `0` chỗ ở BE dù FE đã có parser `ProblemDetail` + `ServerErrorsDirective`) — chỉ đổi khi có versioned contract để tránh breaking change.
  - [ ] **`langchain4j`** đang ghim `1.10.0-beta18` — cân nhắc nâng lên bản stable khi có mạng.
  - [ ] **Pattern toàn hệ thống**: `JpaSpecificationExecutor` thay JPQL filter dài, realtime SSE cho hàng đợi phát bắp `combo_orders` qua `AfterCommit.run(...)`.

### 8.2. Angular 20, TypeScript 5.8 & Tailwind v4
- **Đã dùng tốt:** **`0`** `*ngIf`/`*ngFor` cũ, **`37`** `input.required()` (`0` `@Input()`/`@Output()` decorator cũ), **`26`** `@let`, **`7`** `@defer`, `provideZonelessChangeDetection()`, `withComponentInputBinding()`, Tailwind v4 `@theme`.
- **Chưa tận dụng / cơ hội nâng cấp:**
  - [ ] Gỡ **`zone.js`** khỏi `angular.json` (`2` chỗ, `polyfills` ~`34.58 kB` raw) và `package.json` sau khi kiểm tra kỹ tương thích `ng-zorro-antd` & Karma.
  - [ ] Chuyển **`2`** `@ViewChild()` decorator cũ còn lại sang `viewChild()` signal query.
  - [ ] Mở rộng `linkedSignal` (hiện `2`), `httpResource`/`rxResource` (hiện `1`), `model()` (hiện `0`) cho các màn/form mới.
  - [ ] Áp dụng đồng đều `app-page-header`, `app-async-view`, `app-data-table`, `injectUrlFilters`, `ServerErrorsDirective` và `dawnPreventDoubleClick` trên các màn Admin cũ.
