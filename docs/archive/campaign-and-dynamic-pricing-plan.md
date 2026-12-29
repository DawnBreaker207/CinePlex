# Holiday Campaigns & Dynamic Pricing Rules Plan (`docs/archive/campaign-and-dynamic-pricing-plan.md`)

> **[ARCHIVED / COMPLETED]** — Batches A–D implemented on `feat/campaign-pricing` (following `feat/combo-counter-collect` `d83314b5`), retained in `docs/archive/` for historical design & cross-project reference (`D:\Code\Go`, `D:\Code\DotNet-Cinema`, `D:\Code\Auction`).

## 1. Goals
1. **Holiday Campaigns:** Group vouchers and promotional articles under a shared theater-wide schedule with `per_user_limit` quota protection.
2. **Dynamic Pricing Rules:** Replace manual per-showtime price edits with seat-type base prices (`STANDARD`, `VIP`, `COUPLE`, `WHEELCHAIR`) plus priority-ordered day-of-week, time-window, or holiday rules and a live preview endpoint `GET /api/v1/pricing/quote?showtimeId=`.

## 2. Schema (`V12__campaigns_and_dynamic_pricing.sql`)

```sql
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

ALTER TABLE `vouchers` ADD COLUMN `campaign_id` bigint DEFAULT NULL;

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
  `day_of_week` tinyint DEFAULT NULL,     -- 1=Mon..7=Sun, NULL=every day
  `start_time` time DEFAULT NULL,
  `end_time` time DEFAULT NULL,
  `specific_date` date DEFAULT NULL,      -- specific holiday override
  `adjust_kind` enum('PERCENT','FIXED') NOT NULL,
  `adjust_value` decimal(12,2) NOT NULL,
  `priority` int NOT NULL DEFAULT 100,
  `active` tinyint(1) NOT NULL DEFAULT 1,
  PRIMARY KEY (`id`)
);
```

## 3. Module Boundaries (`ModularArchitectureTest`)
- **Campaign:** Lives in `dawn-catalog` alongside `Voucher` & `Article`, exposing `CampaignModuleApi`.
- **Pricing Rules:** Lives in `dawn-cinema` alongside `Showtime` & `SeatInstance`, exposing `PricingModuleApi.quote(showtimeId)` so `dawn-booking` snapshots server-side prices on `HOLD` (`I2`).
- **Audit:** All mutations to `campaigns` and `pricing_rules` emit `audit_log` entries viewable in the Audit Diff Drawer.

## 4. API & Frontend
- **Admin APIs (`MANAGER`/`ADMIN`/`OWNER`):** `/api/v1/admin/campaigns`, `/api/v1/admin/pricing-rules`, `/api/v1/admin/pricing/base`.
- **Public APIs:** `GET /api/v1/campaigns`, `GET /api/v1/pricing/quote?showtimeId=`.
- **Frontend:** `/admin/campaigns` and `/admin/pricing` (base price table + rule list + live quote preview).

## 5. Verification Gates
- Concurrency: campaign `per_user_limit` enforced via `CampaignRepository.findByIdForUpdate` (`PESSIMISTIC_WRITE`).
- Snapshot: changing `pricing_rules` after a booking is `PAID` does not alter `ticket.price`.
- All ArchUnit, OpenAPI snapshot, `ng lint`, `ng build`, Karma, and Playwright Light/Dark checks pass.

## 6. Feature Comparison Matrix (`D:\Code\Go` & `D:\Code\DotNet-Cinema`)

> Reference matrix captured 2026-12-29 against `D:\Code\Go` (`router.go`, `000001..000012`) and `D:\Code\DotNet-Cinema` (`Controllers/Api/*`). Corresponding business items live in [user-story.md](../business/user-story.md) §5 (`BL-01`..`BL-14`).

### 6.1. Group A — Reference-Implemented Features (`P1`/`P2`/`P3`)

| ID | Priority | Item | Reference Evidence | CinePlex Status |
| --- | --- | --- | --- | --- |
| `BL-01` | **P1** | **End-to-End Combos** (Admin CRUD, Client checkout, Counter POS, Pickup `collect`) | `Go` `000006_combo`, `000011_combo_counter`; `DotNet-Cinema` `ComboController.cs` | **Completed (`d83314b5`)**: `V10`/`V11`, `ComboAdminController`, `CounterOpsController`, `/admin/combos`, POS tabs, 4-step checkout |
| `BL-02` | **P1** | **Paper Ticket Pickup (`collect`), Ticket Lookup & Daily Box-Office Summary** | `Go` `000012_booking_collect`; `DotNet-Cinema` `StaffController.cs` | **Completed (`d83314b5`)**: `POST /api/v1/reservation/{code}/collect`, `GET /api/v1/staff/orders/lookup`, `GET /api/v1/staff/boxoffice/day` |
| `BL-03` | **P2** | **Holiday Campaigns** (`per_user_limit`) | `Go` `000009_promo`; `DotNet-Cinema` `CampaignController.cs` | **Implemented (`4ab1bc4b` + `72cbfce7`)**: `V12`, `CampaignController`, `/admin/campaigns`, `PESSIMISTIC_WRITE` limit enforcement |
| `BL-04` | **P2** | **Dynamic Pricing Rules** | `Go` `000010_pricing`; `DotNet-Cinema` `PricingController.cs` | **Implemented (`4ab1bc4b`)**: `V12`, `PricingPolicyEngine` (Java 21 `sealed`), `PricingController`, `/admin/pricing` |
| `BL-05` | **P2** | **Self-Service Password Change & Transaction History** | `PUT /users/me/password`, `GET /users/me/transactions` | **Completed (`41b4e17b`)**: `PUT /api/v1/auth/password`, `GET /api/v1/payment/me/transactions`, `/profile` tabs |
| `BL-06` | **P2** | **Decree 13/2023 Compliance & Notification Preferences** | `POST /auth/terms-accept`, `DELETE /users/me`, `000008_notification_preferences` | **Completed (`41b4e17b` + `97636fa0`)**: `V13`, `AccountPrivacyServiceImpl`, `UserAnonymizedBookingListener`, `/profile` |
| `BL-07` | **P3** | **Room Builder & Advanced Seat Editor** (`templates`, `clone`, `merge`/`split`) | `Go` `/admin/hall-templates`, `/clone`; `DotNet-Cinema` `POST .../seats/split` | **Completed (`2ca73b42`)**: `RoomToolsController`, `room.service.ts`, `/admin/theater/:theaterId/rooms` |

### 6.2. Group B — Long-Term Reference Backlog (`BL-08`..`BL-14`)
- `BL-08` **Loyalty**, `BL-09` **Membership**, `BL-10` **Virtual Queue**, `BL-11` **Waitlist**, `BL-13` **Unified Ledger**: *Deferred*.
- `BL-12` **Adjacent Seat Suggestions & Single-Seat Gap Warning**: **Implemented** (`GET /api/v1/seats/showtime/{showtimeId}/suggest`, `SeatSuggestionEngine`).
- `BL-14` **VAT E-Invoicing**: *Blocked-external (requires e-invoice vendor contract and tax registration)*.

### 6.3. Group C — CinePlex Differentiators
- RS256 JWKS, TOTP MFA, dual Account+IP Lua `LoginLockoutService`, VNPay/MoMo/VietQR HMAC webhooks, 2-step refund approval, Read-Only `dawn-ai` + Classical ML, SHA-256 `audit_log` chain, and ArchUnit-enforced 10-module architecture.

## 7. Cross-Project Engineering Patterns (`2026-12-29`)

- **Fraud & Risk (`D:\Code\Fraud-Detection`):** Implemented `FraudDecisionEngine` (zero-I/O, Java 21 `sealed RiskSignal` + exhaustive `switch`, `FraudDecisionEngineTest`).
- **Concurrency & Virtual Threads (`D:\Code\Realtime`, `D:\Code\Redis`):** Implemented `BoundedBatchRunner` (`Semaphore` + Virtual Threads + `sealed ItemOutcome` + `Collectors.teeing`).
- **Pre-deploy & Edge (`D:\Code\Go-Devops`, `D:\Code\DotNet-Cinema`):** Added `infra/scripts/pre-deploy-guard.ps1` and `PageSpecArgumentResolverTest` boundary/sort-injection tests.
- **Scale & Concurrency (`D:\Code\Auction`, `D:\Code\Warehouse`):** Implemented `StateMachineValidator`, `ShowtimeSummaryReadService` (`JdbcClient` + Virtual Threads), `ShowtimeQueryService` / `VoucherQueryService`, `OutboxBatchProcessor` Claim-then-Publish, `QueryCountIT`, `SeatHoldLuaRaceIT`, `DataRetentionSchedulerIT`, `BoundedBatchRunner`, `NioExportStreamer`, `SafeStorageService`, `WakeLockService`, `benchmark_1m_queries.sql`, and `adr-001` / `adr-002`.
