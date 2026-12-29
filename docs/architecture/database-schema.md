# Database Design & Canonical Enum Matrix (`docs/architecture/database-schema.md`)

> MySQL 8.4.5 InnoDB schema and canonical enum matrix managed by Flyway (`V1`–`V18` in `classpath:db/migration/schema/`; local demo seeds in `classpath:db/seed/` for `local` profile only).

## 0. General Conventions

| Convention | Value |
| --- | --- |
| Engine / Charset | InnoDB, `utf8mb4 / utf8mb4_unicode_ci` |
| Primary key | `BIGINT AUTO_INCREMENT` on all tables; `reservation` uses `id BIGINT` PK + `reservation_code VARCHAR(20) UNIQUE` (`CP-YYMMDD-XXXXXX`); `audit_log` uses composite PK `(id, created_at)` (`V18`) |
| Audit timestamp | Every table tracks `created_at` and `updated_at` (`DATETIME`, standardized in `V18`) |
| Soft delete (`BR-11`) | Catalog/Cinema/Identity entities (`users`, `movie`, `theater`, `room`, `seat_template`, `article`) use `is_active BOOLEAN NOT NULL DEFAULT TRUE`; `showtime` uses `status = 'CANCELED'`; `vouchers` uses `status = 'ARCHIVED'`. No hard deletes in business flows. |
| Currency | `DECIMAL(12,2)` in DB (`V18`) / `BigDecimal` in Java (VND) |
| Status & Enums | Defined once in Canonical Enum Matrix (§1) and enforced at DB + JPA layers (`VARCHAR(24)` + `CHECK` in `V18`) |
| Seat architecture | Split into 2 layers: **template** (`seat_template`, static per room) and **instance** (`seat_instance`, snapshotted per showtime) |

## 1. Canonical Enum Matrix (Single Source of Truth)

| Enum | Canonical Values | DB Column(s) | Notes |
| --- | --- | --- | --- |
| `URole` | `USER`, `STAFF`, `MANAGER`, `ADMIN`, `OWNER` | `roles.name` | `MODERATOR` is retired/unused |
| `MovieLanguage` | `vi`, `en` | `movie.language` | Enum-mapped |
| `AgeRating` | `P`, `C13`, `C16`, `C18` | `movie.age_rating` | Enum-mapped |
| `ArticleStatus` | `DRAFT`, `PUBLISHED`, `ARCHIVED` | `article.status` | `ARCHIVED` = soft-deleted |
| `ArticleType` | `NEWS`, `PROMOTION`, `UNKNOWN` | `article.type` | |
| `SeatType` | `NORMAL`, `VIP`, `COUPLE`, `WHEELCHAIR` | `seat_template.seat_type` | Canonical across `dawn-cinema` and FE |
| `TicketType` | `NORMAL`, `VIP`, `COUPLE`, `WHEELCHAIR` | `ticket.ticket_type` | Matches `SeatType` |
| `SeatStatus` | `AVAILABLE`, `BOOKED`, `RESERVED` | `seat_instance.status` | Redis soft-hold is projected as `HOLD` on FE seat map |
| `ShowtimeStatus` | `ACTIVE`, `CANCELED` | `showtime.status` | Client queries filter `ACTIVE` (`BR-09`) |
| `ReservationStatus` | `PENDING`, `CONFIRMED`, `CANCELED`, `FAILED`, `EXPIRED` | `reservation.status` | `REFUNDED` retired from `ReservationStatus` (`PaymentStatus` owns refund state); `ck_reservation_paid_status` allows `is_paid=TRUE` only on `CONFIRMED` |
| `ReservationChannel` | `ONLINE`, `COUNTER` | `reservation.channel` | Online vs box-office POS |
| `PaymentMethod` | `MOMO`, `VNPAY`, `ZALOPAY`, `VIETQR`, `MOCK`, `CASH`, `CARD_POS`, `TRANSFER`, `UNKNOWN` | `payment.method` | `CASH` / `CARD_POS` / `TRANSFER` for counter sales |
| `PaymentStatus` | `PENDING`, `PAID`, `FAILED`, `CANCELED`, `REFUND_PENDING`, `REFUNDED` | `payment.status` | `ck_payment_paid_at` requires `paid_at IS NULL` for `PENDING`/`FAILED`/`CANCELED` |
| `VoucherStatus` | `SCHEDULED`, `ACTIVE`, `PAUSED`, `EXPIRED`, `EXHAUSTED`, `PENDING_APPROVAL`, `ARCHIVED` | `vouchers.status` | Maker-checker + soft delete |
| `DiscountType` | `FIXED`, `PERCENT` | `vouchers.discount_type` | |
| `OutboxStatus` | `PENDING`, `PROCESSING`, `SENT`, `FAILED`, `DEAD` | `outbox.status` | `PROCESSING` used by Claim-then-Publish worker |

## 2. Identity & Security (`V1`, `V8`, `V9`, `V13`)

- **`users`**: `id`, `username` (UNIQUE), `email` (UNIQUE), `password` (bcrypt), `avatar`, `address`, `phone`, `is_active`, `email_verified`, `terms_version`, `terms_accepted_at`, `created_at`, `updated_at`.
- **`roles`, `user_role`, `admin_permissions`**: role definitions (`URole`) and granular permission keys.
- **`refresh_token`**: `id`, `user_id` (FK -> `users` `ON DELETE CASCADE`), `token_hash` (SHA-256, UNIQUE), `family_id` (rotation reuse detection), `revoked_at`, `expiry_date`, `user_agent`, `ip_address`.
- **`jwk_keys`, `user_totp_secrets`, `user_totp_backup_codes`, `notification_preferences`**: RS256 JWKS keys (AES-256-GCM encrypted private key), RFC 6238 TOTP MFA, and Decree 13 notification consent.

## 3. Catalog (`V2`, `V4`, `V12`)

- **`movie`, `genre`, `movie_genre`, `review`, `article`**: movie metadata, unique `(user_id, movie_id)` moderated reviews, and `NEWS`/`PROMOTION` articles.
- **`campaigns`, `vouchers`, `user_voucher`, `pricing_rules`, `seat_base_prices`**: holiday campaigns with `per_user_limit`, vouchers with optimistic lock `version`, wallet claims vs direct-code redemptions (`claimed`), and dynamic pricing rules.

## 4. Cinema (`V3`, `V18`)

- **`theater` & `room` & `seat_template`**: theater hierarchy, room types (`2D`/`3D`/`IMAX`), and static seat grid `(room_id, row_label, seat_number)`.
- **`showtime`**: `id`, `movie_id` (`ON DELETE RESTRICT`), `room_id` (`ON DELETE RESTRICT`), `show_date`, `show_time`, `end_time`, `price`, `vip_price`, `status` (`ACTIVE`/`CANCELED`).

## 5. Booking, Combos & Payment (`V5`, `V10`, `V11`, `V16`–`V18`)

- **`reservation`**: `id`, `reservation_code` (UNIQUE), `user_id`, `showtime_id`, `channel`, `customer_name`, `customer_phone`, `status` (`VARCHAR(24)` + `CHECK`), `original_amount`, `discount_amount`, `combo_amount`, `total_amount` (`DECIMAL(12,2)`), `voucher_code`, `idempotency_key`, `expired_at`, `is_paid`, `is_deleted`, `checked_in`, `checked_in_at`, `collected_at`, `collected_by`.
- **`seat_instance`**: `id`, `showtime_id`, `seat_template_id`, `show_date` (`V18`), `status` (`VARCHAR(24)` + `CHECK`), `reservation_id`, `price`; `ON DELETE RESTRICT` on FKs (`V18`).
- **`ticket`**: `id`, `reservation_id`, `seat_instance_id` (UNIQUE), `seat_label` (`VARCHAR(16)`, `V18`), `ticket_type`, `price`, `created_at`, `updated_at`.
- **`payment`**: `id`, `reservation_id` (`BIGINT`, `V18` dual-write), `reservation_code`, `payment_intent_id`, `txn_ref` (UNIQUE), `gateway_txn_ref` (UNIQUE), `gateway_response` (`JSON`, scrubbed > 90d), `amount` (`DECIMAL(12,2)`), `method`, `status` (`VARCHAR(24)` + `CHECK`), `seat_snapshot` (`TEXT`, scrubbed > 90d), `paid_reservation_code` (generated UNIQUE column), `checked_at`, `paid_at`.
- **`combos`, `combo_orders`, `combo_order_items`, `reservation_combos`**: standalone counter combo orders and online reservation combo add-ons.

## 6. Events, Audit, Rollup & AI (`V6`, `V7`, `V17`, `V18`)

- **`outbox` & `processed_events`**: transactional outbox (`PENDING`/`PROCESSING`/`SENT`/`FAILED`/`DEAD`) + idempotent consumer deduplication.
- **`audit_log`**: append-only (`trg_audit_log_no_update`/`no_delete`) with composite PK `(id, created_at)` (`V18`) and SHA-256 hash chain (`prev_hash`, `entry_hash`).
- **`daily_revenue_rollup` (`V17`)**: pre-aggregated daily revenue by `(stat_date, theater_id, movie_id)` queried by `DashboardRepository.getTotalRevenueFromRollup(...)`.
- **`cinema_anomaly_flags` (`V7`)**: scalper / voucher-abuse anomaly flags generated by `CinemaAnomalyDetector`.
