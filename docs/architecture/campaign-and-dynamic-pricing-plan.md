# Kế hoạch Mở rộng: Campaign Dịp Lễ & Dynamic Pricing Rules

> Tham khảo từ mô hình thực tế đã kiểm chứng ở `D:\Code\Go` (`PLAN_CAMPAIGN.md`, `features/campaign/`, `features/pricing/`).
> **Trạng thái:** Đã hoàn tất triển khai các hạng mục khả thi (Batches A–D) trên nhánh `feat/campaign-pricing` (trước đó `feat/combo-counter-collect` đã merge tại `d83314b5`). Các mục cần tài khoản/giấy phép ngoài hoặc rủi ro breaking contract được gắn nhãn rõ (`blocked-external` / `deferred`).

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
| `BL-01` | **P1** | **Combo bắp nước trọn vòng** (Admin CRUD, Client checkout, Bán quầy, Hàng đợi phát bắp `collect`) | `Go`: `000006_combo`, `000011_combo_counter`, `/admin/concessions`, `/staff/combo-orders`, `/staff/combo-orders/pending`, `POST .../collect`. `DotNet-Cinema`: `ComboController.cs` cùng bộ endpoint. | **Đã hoàn thành (`d83314b5`)**: `V10`/`V11`, `ComboAdminController`, `CounterOpsController`, `/admin/combos`, POS tab + hàng đợi phát bắp, client checkout 4 bước. | - [x] CRUD Admin `/api/v1/admin/combos` + màn `/admin/combos`<br>- [x] Bán combo tại quầy + trạng thái `COLLECTED` + hàng đợi phát bắp<br>- [x] Mở lại bước Combo client và đảm bảo `BR-12` (server tính tiền) |
| `BL-02` | **P1** | **Xác nhận giao vé giấy (`collect`), tra đơn theo mã vé & báo cáo quầy trong ngày** | `Go`: `000012_booking_collect`, `POST /staff/orders/:id/collect`, `GET /staff/tickets/:code/order`, `GET /staff/boxoffice/day`. `DotNet-Cinema`: `StaffController.cs` khớp 1:1. | **Đã hoàn thành (`d83314b5`)**: `POST /api/v1/reservation/{code}/collect`, `GET /api/v1/staff/orders/lookup`, `GET /api/v1/staff/boxoffice/day`. | - [x] Flyway thêm `collected_at` + endpoint `POST .../collect`<br>- [x] Endpoint tra đơn theo mã vé lẻ cho POS/Check-in<br>- [x] Panel doanh thu quầy trong ngày (`CASH`/`CARD`/online) |
| `BL-03` | **P2** | **Campaign dịp lễ** (gom voucher + combo + bài đăng, `per_user_limit`) | `Go`: `000009_promo`, `campaign_service.go`, `/admin/campaigns/*`, `/campaigns`. `DotNet-Cinema`: `CampaignController.cs`. | **Đã triển khai (`4ab1bc4b`)**: `V12`, `CampaignController` (`dawn-catalog`), `/admin/campaigns`, attach/detach voucher & bài viết. *(Atomic voucher campaign quota/section `/promotion` nâng cấp tiếp theo nhu cầu.)* | - [x] Flyway bảng `campaigns`, `campaign_articles`, `vouchers.campaign_id`<br>- [ ] Chống ôm quota theo user (atomic CAS + `removeVoucher` hoàn lượt — deferred refinement)<br>- [x] Màn `/admin/campaigns` |
| `BL-04` | **P2** | **Dynamic Pricing Rules** (giá cơ bản theo loại ghế + rule cộng/trừ + preview `quote`) | `Go`: `000010_pricing`, `pricing_service.go`, `/admin/pricing/*`, `/pricing`, `/pricing/quote`. `DotNet-Cinema`: `PricingController.cs`. | **Đã triển khai (`4ab1bc4b`)**: `V12`, `PricingPolicyEngine` (Java 21 `sealed`), `PricingController` (`/api/v1/pricing`, `/quote`, `/admin/pricing/*`), `/admin/pricing`. | - [x] Flyway `seat_base_prices` + `pricing_rules`<br>- [x] `PricingPolicyEngine` & API preview `/api/v1/pricing/quote`<br>- [x] Màn `/admin/pricing` + preview breakdown |
| `BL-05` | **P2** | **Đổi mật khẩu trực tiếp & Lịch sử giao dịch thanh toán** | `Go` & `DotNet-Cinema`: `PUT /users/me/password`, `GET /users/me/transactions`. | **Đã hoàn thành (`41b4e17b`)**: `PUT /api/v1/auth/password`, `GET /api/v1/payment/me/transactions`, tab mới trong `/profile`. | - [x] `PUT /api/v1/auth/password` + revoke sessions khác (`I1`)<br>- [x] `GET /api/v1/payment/me/transactions`<br>- [x] Gắn vào tab trong `/profile` |
| `BL-06` | **P2** | **Nghị định 13/2023 & tùy chọn thông báo** (`terms-accept`, tự xóa ẩn danh hóa, `notification-preferences`) | `Go` & `DotNet-Cinema`: `POST /auth/terms-accept`, `DELETE /users/me`, `000008_notification_preferences`. | **Đã hoàn thành (`41b4e17b`)**: `V13`, `AccountPrivacyService`, `POST /api/v1/user/me/terms-accept`, `DELETE /api/v1/user/me`, `GET/PUT /api/v1/user/me/notification-preferences`, `privacy-settings.component.ts`. | - [x] Lưu `terms_version` + `terms_accepted_at`<br>- [x] `DELETE /api/v1/user/me` (chặn nhân sự, ẩn danh PII, revoke token)<br>- [x] Bảng `notification_preferences` + UI `/profile` |
| `BL-07` | **P3** | **Editor phòng chiếu & sơ đồ ghế nâng cao** (templates, clone, thêm/xóa hàng-cột, `merge`/`split` ghế đôi) | `Go`: `/admin/hall-templates`, `/clone`, `/seats/{rows,columns,merge}`. `DotNet-Cinema`: có thêm **`POST .../seats/split`**. | **Đã triển khai BE (`2ca73b42`)**: `RoomToolsController` (`/rooms/templates`, `/{roomId}/clone`, `/seats/merge`, `/seats/split`). | - [x] Endpoint `templates` + `clone` phòng<br>- [x] API `merge` 2 ghế đơn → `COUPLE` & `split` ngược lại<br>- [ ] Bổ sung nút thao tác nhanh hàng/cột trên `/admin/theater/:theaterId/rooms` *(deferred UI enhancement)* |

### 6.2. Nhóm B — Chỉ có trong tài liệu `D:\Code\Go\SRS_SUPPLEMENT.md` (Backlog tham khảo)

Các hạng mục dưới đây **không có route** trong `router.go` hiện tại của `D:\Code\Go` hay `DotNet-Cinema`; ghi lại làm backlog dài hạn (`BL-08`..`BL-14`):
- `BL-08` **Loyalty** *(deferred — sản phẩm tùy chọn chưa chốt schema)*.
- `BL-09` **Membership** *(deferred — sản phẩm tùy chọn chưa chốt schema)*.
- `BL-10` **Virtual Queue** *(deferred — bật khi có traffic bom tấn thật)*.
- `BL-11` **Waitlist** *(deferred — FIFO khi hold hết hạn giải phóng ghế)*.
- [x] `BL-12` **Gợi ý ghế liền kề & cảnh báo ghế lẻ** (`GET /api/v1/seats/showtime/{showtimeId}/suggest`, `SeatSuggestionEngine` + unit test).
- `BL-13` **Ledger thống nhất** *(deferred — ưu tiên trước khi có nguồn tiền thứ 5 như Gift card)*.
- `BL-14` **Hóa đơn điện tử VAT** *(blocked-external — cần tài khoản/hợp đồng VNPT/Viettel/MISA & đăng ký cơ quan thuế theo NĐ 123/2020, TT 78/2021)*.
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
- [ ] **Rule Engine cấu hình động trong DB** (`FraudRule` + `RuleConfig`): *deferred* (cần yêu cầu vận hành cụ thể trước khi thêm bảng).
- [x] **Decision Engine 4 bậc** (`APPROVE` → `FLAGGED` → `SOFT_BLOCK` → `HARD_BLOCK`): đã triển khai `FraudDecisionEngine` (pure zero-I/O, Java 21 `sealed RiskSignal` + exhaustive `switch`, trả `reasons[]` cho `dawn-ai`) kèm `FraudDecisionEngineTest`.
- [ ] **Risk Profile tích lũy & AI Explainability**: *deferred* (nền tảng `reasons[]` đã sẵn sàng trong `FraudDecisionEngine`).

### 7.2. Realtime, backpressure & Redis (`D:\Code\Realtime`, `D:\Code\Redis`)
- [x] **Bounded concurrency + Virtual Threads** (`BoundedBatchRunner` dùng `Semaphore` + Virtual Threads + `sealed ItemOutcome` + `Collectors.teeing`, `2ca73b42`).
- [ ] **Tư duy `Propagator` & kiểm tra "bị chạm"**: *deferred* (tối ưu khi cần giảm phát sự kiện SSE dư).

### 7.3. CI/CD, container & rollback (`D:\Code\Go-Devops`)
- [ ] **Immutable `:sha` image + prod overlay rollback**: *blocked-external* (chưa có VPS / container registry prod).
- [ ] **Pre-deploy env guard + retry healthcheck**: *blocked-external* (chưa có pipeline VPS prod).
- [ ] **Containerized test runner (`docker-compose.test.yml`)**: *deferred* (môi trường local chạy trực tiếp Maven/Karma).

### 7.4. Motion, kỷ luật test & bảo mật biên (`D:\Code\DotNet-Cinema`)
- [ ] **Motion token parity test**: *deferred*.
- [x] **Test biên phân trang & chống sort injection** (`PageSpecArgumentResolverTest`: `page=-1`, `size=0`, `size=999`, sort SQL injection sanitization).

### 7.5. Bài học thực chiến phi-SaaS (`D:\Code\Auction/docs`)
- [x] **Khớp `spring.servlet.multipart` (`10MB`)** đã có sẵn trong `application.yml`.
- [x] **Tài liệu `benchmark_1m_queries.sql`** để đo `EXPLAIN ANALYZE` (`2ca73b42`).
- [ ] **Keyset pagination (`after`) / Awaitility / ESLint custom rules / multi-node review**: *deferred*.

### 7.6. Concurrency, State Machine & Retry (`D:\Code\Warehouse`)
- [x] **`StateMachineValidator` tập trung** (`dawn-common/.../StateMachineValidator.java` + `StateMachineValidatorTest`, `2ca73b42`).
- [x] **DB `CHECK` constraint làm lưới an toàn cuối** (`ck_campaign_window` trong `V12`, ràng buộc hiện có trong `V10..V13`).
- [ ] **Retry có trần + rollback phần dở dang**: *deferred* (dùng kèm `BoundedBatchRunner` khi có job đối soát mới).

> *Đã khảo sát nhanh và bỏ qua (không phát sinh pattern mới cho CinePlex): `D:\Code\AI-Agents` (FastAPI scraper), `D:\Code\be-template`, `D:\Code\fe-template`, `D:\Code\Spring-Showcase` (scaffold rỗng/mẫu), `D:\Code\umami` (repo bên thứ ba).*

---

## 8. Kiểm toán tính năng ngôn ngữ / framework & Design Patterns (2026-12-29)

> Đo trực tiếp trên codebase CinePlex sau đợt triển khai `feat/combo-counter-collect` (`bf4c8ff2`).

### 8.1. Java 21 & Spring Boot 3.5.3
- **Đã dùng tốt:** Virtual Threads (`spring.threads.virtual.enabled=true`), **`46`** `record` (`14` ở `dawn-booking`), **`32`** Sequenced Collections (`getFirst()`/`getLast()`), **`17`** pattern matching `instanceof`, **`19`** `RestClient` (`0` `RestTemplate`), **`3`** `@MockitoBean` (`0` `@MockBean`).
- **Chưa tận dụng / cơ hội nâng cấp:**
  - [x] **`sealed` interface/class + exhaustive `switch`** — đã áp dụng ở `PricingPolicyEngine` (`4ab1bc4b`), `BoundedBatchRunner` (`2ca73b42`) và `FraudDecisionEngine`.
  - [ ] **RFC 9457 `ProblemDetail`** — *deferred* (giữ nguyên hợp đồng `ResponseObject`, không breaking change).
  - [ ] **`langchain4j`** đang ghim `1.10.0-beta18` — *blocked-external / deferred* (chờ nâng cấp có kiểm chứng ổn định).
  - [ ] **Pattern toàn hệ thống**: `JpaSpecificationExecutor` / SSE cho hàng đợi phát bắp — *deferred*.

### 8.2. Angular 20, TypeScript 5.8 & Tailwind v4
- **Đã dùng tốt:** **`0`** `*ngIf`/`*ngFor` cũ, **`37`** `input.required()` (`0` `@Input()`/`@Output()` decorator cũ), **`26`** `@let`, **`7`** `@defer`, `provideZonelessChangeDetection()`, `withComponentInputBinding()`, Tailwind v4 `@theme`, **`0`** `@ViewChild()` decorator cũ.
- **Chưa tận dụng / cơ hội nâng cấp:**
  - [ ] Gỡ **`zone.js`** khỏi `angular.json` (`2` chỗ, `polyfills` ~`34.58 kB` raw) và `package.json` — *deferred* (cần kiểm chứng toàn bộ `ng-zorro-antd` & Karma).
  - [x] Chuyển **`2`** `@ViewChild()` decorator cũ còn lại (`rooms.component.ts`) sang `viewChild()` signal query (`2ca73b42`).
  - [ ] Mở rộng `linkedSignal` (hiện `2`), `httpResource`/`rxResource` (hiện `1`), `model()` (hiện `0`) cho các màn/form mới.
  - [ ] Áp dụng đồng đều `app-page-header`, `app-async-view`, `app-data-table`, `injectUrlFilters`, `ServerErrorsDirective` và `dawnPreventDoubleClick` trên các màn Admin cũ.

---

## 9. Kỹ thuật & Design Patterns chuyên sâu từ `D:\Code\Auction` (phi-SaaS)

> **Cập nhật:** 2026-12-29 — đọc trực tiếp source code `D:\Code\Auction` (đã loại toàn bộ SaaS/Multi-tenant) và kiểm chứng đối chiếu với code CinePlex.

### 9.1. Backend — kiến trúc, hiệu năng & đồng thời
- [ ] **Composite Read + `JdbcClient` + Virtual Threads fan-out** (`CompositeAuctionRoomService.java`): màn đọc nặng (chi tiết phim + lịch chiếu + ghế trống + combo + review; hoặc tổng quan dashboard) gom 4–5 truy vấn **đọc song song** bằng `Executors.newVirtualThreadPerTaskExecutor()` + `JdbcClient` nhẹ (bỏ overhead Hibernate entity graph). *(CinePlex hiện: `0` `JdbcClient`, `0` `newVirtualThreadPerTaskExecutor`.)*
- [ ] **Single-Statement Conditional SQL + `statement_timestamp()`** (`03-realtime-and-concurrency.md` §3): đưa toàn bộ điều kiện nghiệp vụ (giờ cắt, trạng thái, hạn giữ ghế, giới hạn lượt) vào **một câu `UPDATE ... WHERE` nguyên tử**, không "đọc Java kiểm tra rồi mới UPDATE".
- [x] **Pure Policy / Rule Engine tách khỏi Service** — đã áp dụng ở `PricingPolicyEngine` (`4ab1bc4b`), `SeatSuggestionEngine` (`BL-12`) và `FraudDecisionEngine`.
- [ ] **CQRS nhẹ (`*QueryService` vs `*CommandService`)**: tách riêng truy vấn chỉ-đọc/DTO mapping (`AuctionCardQueryService`, `MyHistoryQueryService`, `OrgDashboardQueryService`) khỏi service ghi giao dịch để giữ class gọn < 300 dòng và tránh N+1.
- [ ] **Hexagonal có chọn lọc (Port & Adapter)**: chỉ áp dụng Port/Adapter cho lõi phức tạp & tích hợp ngoài (thanh toán, lưu trữ, AI anomaly/estimator `AnomalyDetector`, `FlagStorePort`), không ép nghi thức thừa cho CRUD đơn giản.
- [ ] **State-versioned realtime event (`stateSeq`)**: gắn số thứ tự tăng dần vào mọi sự kiện SSE/WS để client phát hiện gói tin mất hoặc đến sai thứ tự và tự resync snapshot.

### 9.2. Frontend — bảo mật, độ bền & DX
- [x] **`SafeStorageService` (SSR-safe & Private-Mode-safe)** (`core/services/safe-storage.service.ts`, `2ca73b42`).
- [x] **Functional Guard Factories** (`core/guards/guard-factories.ts`).
- [x] **Centralized `PATHS`** (`core/routes/paths.ts`, `2ca73b42`).
- [x] **`WakeLockService` (Screen Wake Lock API)** (`core/services/wake-lock.service.ts`, đã gắn vào `check-in.component.ts`).
- [x] **`error-reasons.ts` mirror** (`core/api/error-reasons.ts`).
- [x] **`SelectivePreloadingStrategy` (CinePlex đã có sẵn)**.

### 9.3. Kiểm thử & bảo đảm chất lượng
- [ ] **Test đếm số lượng query (`QueryCountTest`)** (`AuctionDataServiceQueryCountTest.java`): khóa chặt giới hạn số câu SQL thực thi cho các màn list/dashboard nhằm bắt ngay hồi quy N+1 khi sửa code. *(CinePlex hiện: `0`.)*
- [ ] **Test bất biến chạy trên DB thật (`AuctionInvariants.java` + `AuctionRaceTest`)**: sau mỗi test đồng thời, chạy bộ SQL assert các bất biến hệ thống (`0` dòng vi phạm) và assert chính xác `== 1` người thắng (không dùng Mockito hay `>= 1`).
- [ ] **Contract test cho Port & Adapter + `SecurityAuditTest` tham số hóa**: mọi adapter cùng cổng (VNPay/MoMo/VietQR/Mock) dùng chung 1 bộ test shape kết quả; quét ma trận role × endpoint đảm bảo không endpoint nào hở quyền.
- [ ] **Tách Playwright `core` vs `feature`** (`BACKLOG.md` `TECH-71`): tách bộ smoke luồng lõi chạy nhanh trên CI khỏi bộ chi tiết/visual audit.

### 9.4. Bổ sung sau khi quét 100% các module còn lại (`platform`, `result`, `notification`, `shared`, `infra`)
- [x] **`BoundedBatchRunner`** (`dawn-common/.../BoundedBatchRunner.java` + test, `2ca73b42`).
- [x] **`NioExportStreamer`** (`dawn-common/.../NioExportStreamer.java`, `2ca73b42`).
- [x] **`StartupWarmUp`** (đã có sẵn trong `dawn-web`).
- [ ] **`PaymentRegistry` & `ExportRenderer`**: *deferred* (giữ nguyên cổng hiện tại, không refactor diện rộng không cần thiết).
- [x] **`NotificationPreferenceService`** (đã hoàn thành trong `BL-06`, `41b4e17b`).
- [x] **FE `shared/utils/typed-query-params.ts`** (`2ca73b42`).
- [x] **FE `shared/utils/rxjs-operators.ts`** (`filterNil`, `throttleFrame`, `pollWhenVisible`, `2ca73b42`).
- [x] **FE Directives & Pipes mới**: `auto-save-draft.directive.ts`, `currency-mask.directive.ts`, `debounce-click.directive.ts`, `in-viewport.directive.ts`, `time-ago.pipe.ts`.
- [x] **Infra `benchmark_1m_queries.sql`** (`2ca73b42`).
