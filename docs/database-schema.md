# Database Design & Canonical Enum Matrix (`database-schema.md`)

> Modular monolithic system (`dawn-*`), single MySQL 8.4 database, schema managed by Flyway (`V1`–`V25` in `classpath:db/migration/schema/`; local demo seeds in `classpath:db/seed/` for `local` profile only).

---

## 0. General Conventions

| Convention | Value |
|---|---|
| Engine / Charset | InnoDB, `utf8mb4 / utf8mb4_unicode_ci` |
| Primary key | `BIGINT AUTO_INCREMENT` on all tables; `reservation` uses `id BIGINT` PK + `reservation_code VARCHAR(20) UNIQUE` (`CP-YYMMDD-XXXXXX`) |
| Audit timestamp | Every table tracks `created_at` and `updated_at` (`V22` added `admin_permissions.updated_at`, `V23` added `ticket.updated_at`) |
| Soft delete (`BR-11`) | Catalog/Cinema/Identity entities (`users`, `movie`, `theater`, `room`, `seat_template`, `article`) use `is_active BOOLEAN NOT NULL DEFAULT TRUE`; `showtime` uses `status = 'CANCELED'`; `vouchers` uses `status = 'ARCHIVED'`. No hard deletes in business flows. |
| Currency | `DECIMAL(10,2)` in DB / `BigDecimal` in Java (VND) |
| Status & Enums | Defined once in Canonical Enum Matrix (§1) and enforced at DB + JPA layers |
| Seat architecture | Split into 2 layers: **template** (`seat_template`, static per room) and **instance** (`seat_instance`, snapshotted per showtime) |

---

## 1. Canonical Enum Matrix (Single Source of Truth)

| Enum | Canonical Values | DB Column(s) | Notes |
|---|---|---|---|
| `URole` | `USER`, `STAFF`, `MANAGER`, `ADMIN`, `OWNER` | `roles.name` | `MODERATOR` is deprecated/unused |
| `MovieLanguage` | `vi`, `en` | `movie.language` | Enum-mapped (`ENUM('vi','en')`) |
| `AgeRating` | `P`, `C13`, `C16`, `C18` | `movie.age_rating` | Enum-mapped |
| `ArticleStatus` | `DRAFT`, `PUBLISHED`, `ARCHIVED` | `article.status` | `ARCHIVED` = soft-deleted |
| `ArticleType` | `NEWS`, `PROMOTION`, `UNKNOWN` | `article.type` | |
| `SeatType` | `NORMAL`, `VIP`, `COUPLE`, `WHEELCHAIR` | `seat_template.seat_type` | Canonical across `dawn-cinema` and FE |
| `TicketType` | `NORMAL`, `VIP`, `COUPLE`, `WHEELCHAIR` | `ticket.ticket_type` | Must match `SeatType` (`V5` had 3 values; requires migration to add `WHEELCHAIR`) |
| `SeatStatus` | `AVAILABLE`, `BOOKED`, `RESERVED` | `seat_instance.status` | Note: Redis soft-hold is projected as `HOLD` on FE seat map |
| `ShowtimeStatus` | `ACTIVE`, `CANCELED` | `showtime.status` | Client queries filter `ACTIVE` (`BR-09`) |
| `ReservationStatus` | `PENDING`, `CONFIRMED`, `CANCELED`, `FAILED`, `EXPIRED` | `reservation.status` | `REFUNDED` is retired (payment refund state lives on `PaymentStatus`); `ck_reservation_paid_status` allows `is_paid=TRUE` only on `CONFIRMED` |
| `ReservationChannel` | `ONLINE`, `COUNTER` | `reservation.channel` | Added in `V21` |
| `PaymentMethod` | `MOMO`, `VNPAY`, `ZALOPAY`, `MOCK`, `CASH`, `UNKNOWN` | `payment.method` | `CASH` required for `BR-10` counter sales |
| `PaymentStatus` | `PENDING`, `PAID`, `FAILED`, `CANCELED`, `REFUND_PENDING`, `REFUNDED` | `payment.status` | `ck_payment_paid_at` requires `paid_at IS NULL` for `PENDING`/`FAILED`/`CANCELED` |
| `VoucherStatus` | `SCHEDULED`, `ACTIVE`, `PAUSED`, `EXPIRED`, `EXHAUSTED`, `PENDING_APPROVAL`, `ARCHIVED` | `vouchers.status` | `PENDING_APPROVAL` (`V11`), `ARCHIVED` (`V20`) |
| `DiscountType` | `FIXED`, `PERCENT` | `vouchers.discount_type` | |
| `OutboxStatus` | `PENDING`, `SENT`, `FAILED`, `DEAD` | `outbox.status` | `V19` retry/cycle support |

---

## 2. Identity / Auth (`V1`, `V14`, `V18`, `V22`)

### users
| Column | Type | Constraint / Notes |
|---|---|---|
| id | BIGINT | PK, auto |
| username | VARCHAR(255) | NOT NULL, UNIQUE |
| email | VARCHAR(255) | NOT NULL, UNIQUE |
| password | VARCHAR(255) | NOT NULL, bcrypt |
| avatar / address / phone | VARCHAR | NULL |
| is_active | BOOLEAN | NOT NULL DEFAULT TRUE |
| email_verified | BOOLEAN | NOT NULL DEFAULT FALSE |
| created_at / updated_at | DATETIME | |

### roles, user_role, admin_permissions (`V14`, `V22`)
- `roles`: `id`, `name` (`URole`).
- `user_role`: `(user_id, role_id)` composite PK.
- `admin_permissions`: `id`, `user_id`, `permission_key` (granular RBAC permissions), `created_at`, `updated_at` (`V22`).

### refresh_token (`V1`, `V18`)
| Column | Type | Notes |
|---|---|---|
| id | BIGINT | PK |
| user_id | BIGINT | FK → users(id) ON DELETE CASCADE |
| token_hash | VARCHAR(128) | NOT NULL, UNIQUE (SHA-256 of opaque token; `V18`) |
| family_id | VARCHAR(64) | NOT NULL (rotation reuse detection) |
| revoked | BOOLEAN | NOT NULL DEFAULT FALSE |
| expiry_date | DATETIME | NOT NULL |

---

## 3. Catalog (`V2`, `V13`)

### movie
| Column | Type | Notes |
|---|---|---|
| id | BIGINT | PK |
| title | VARCHAR(255) | NOT NULL |
| original_title | VARCHAR(255) | NULL |
| poster / backdrop | VARCHAR(255) | Poster/backdrop URL (`/assets/posters/*` or Cloudinary) |
| overview | TEXT | |
| duration | INT | NOT NULL (minutes) |
| release_date | DATE | |
| imdb_id / film_id | VARCHAR(255) | |
| country | VARCHAR(50) | |
| language | ENUM('vi','en') | DEFAULT 'vi' |
| trailer_url | VARCHAR(500) | YouTube URL |
| age_rating | ENUM('P','C13','C16','C18') | |
| is_active | BOOLEAN | NOT NULL DEFAULT TRUE |
| created_at / updated_at | DATETIME | |

### genre, movie_genre, review (`V13`), article
- `genre` + `movie_genre`: many-to-many.
- `review`: `(user_id, movie_id)` UNIQUE, `rating` 1–5, `moderated` (`V13`), `is_active`.
- `article`: `title`, `slug` (UNIQUE), `summary`, `thumbnail`, `content` (`LONGTEXT`), `author_id` (nullable, `ON DELETE SET NULL`), `status` (`ArticleStatus`), `type` (`ArticleType`), `views`, `is_active`.

---

## 4. Cinema (`V3`, `V12`)

### theater & room & seat_template
- `theater`: `id`, `name` (NOT NULL, UNIQUE), `location` (nullable), `is_active` (`DEFAULT TRUE`).
- `room`: `id`, `theater_id` (FK), `name` (UNIQUE per theater), `room_type` (`DEFAULT '2D'`), `total_seats` (`DEFAULT 0`), `is_active`.
- `seat_template`: `id`, `room_id` (FK), `row_label`, `seat_number`, `seat_type` (`SeatType`), `pos_x`, `pos_y`, `is_active`, UNIQUE `(room_id, row_label, seat_number)`.

### showtime (`V3`, `V12`, `V26`)
| Column | Type | Notes |
|---|---|---|
| id | BIGINT | PK |
| movie_id | BIGINT | FK → movie, `ON DELETE RESTRICT` (`V26`) |
| room_id | BIGINT | FK → room, `ON DELETE RESTRICT` (`V26`) |
| show_date | DATE | NOT NULL |
| show_time | TIME | NOT NULL |
| end_time | TIME | NULL |
| price | DECIMAL(10,2) | NOT NULL DEFAULT 0.00 (standard seat price) |
| vip_price | DECIMAL(10,2) | NULL (VIP seat price) |
| status | VARCHAR(20) | NOT NULL DEFAULT `'ACTIVE'` (`ShowtimeStatus`: `ACTIVE`, `CANCELED`) |
| created_at / updated_at | DATETIME | |

---

## 5. Booking & Payment (`V5`, `V15`, `V16`, `V17`, `V21`, `V23`, `V26`)

### reservation
| Column | Type | Notes |
|---|---|---|
| id | BIGINT | PK, auto |
| reservation_code | VARCHAR(20) | NOT NULL, UNIQUE (`CP-YYMMDD-XXXXXX` / `CT-XXXXXXXX`) |
| user_id | BIGINT | FK → users, `ON DELETE RESTRICT` (`V26`) |
| showtime_id | BIGINT | FK → showtime, `ON DELETE RESTRICT` (`V26`) |
| channel | ENUM('ONLINE','COUNTER') | NOT NULL DEFAULT `'ONLINE'` (`V21`) |
| customer_name / customer_phone | VARCHAR | NULL (`V21` counter walk-in info) |
| status | ENUM('PENDING','CONFIRMED','CANCELED','FAILED','EXPIRED','REFUNDED') | DEFAULT `'PENDING'` |
| original_amount / discount_amount / total_amount | DECIMAL(10,2) | `total_amount` = price after voucher |
| voucher_code | VARCHAR(50) | NULL |
| idempotency_key | VARCHAR(64) | NULL, UNIQUE |
| expired_at | DATETIME | NULL (soft-hold deadline `BR-01`) |
| is_paid | BOOLEAN | DEFAULT FALSE (`ck_reservation_paid_status`: true only if `CONFIRMED`) |
| is_deleted | BOOLEAN | DEFAULT FALSE |
| checked_in / checked_in_at | BOOLEAN / DATETIME | Gate entry (`V15`, `BR-10`) |

### seat_instance
| Column | Type | Notes |
|---|---|---|
| id | BIGINT | PK |
| showtime_id | BIGINT | FK → showtime |
| seat_template_id | BIGINT | FK → seat_template |
| status | ENUM('AVAILABLE','BOOKED','RESERVED') | DEFAULT `'AVAILABLE'` |
| reservation_id | BIGINT | FK → reservation(id) (`ON DELETE SET NULL`) |
| price | DECIMAL(10,2) | NOT NULL (locked at showtime creation) |

### ticket (`V5`, `V23`)
| Column | Type | Notes |
|---|---|---|
| id | BIGINT | PK |
| reservation_id | BIGINT | FK → reservation(id), `ON DELETE RESTRICT` (`V26`) |
| seat_instance_id | BIGINT | FK → seat_instance(id), `ON DELETE RESTRICT`, UNIQUE (`V26`) |
| ticket_type | ENUM('NORMAL','VIP','COUPLE','WHEELCHAIR') | NOT NULL (add `WHEELCHAIR` to match `SeatType`) |
| price | DECIMAL(10,2) | NOT NULL |
| created_at / updated_at | DATETIME | `V23` added `updated_at` |

### payment (`V5`, `V16`, `V17`, `V21`)
| Column | Type | Notes |
|---|---|---|
| id | BIGINT | PK |
| reservation_code | VARCHAR(20) | NOT NULL (decoupled from `dawn-booking`) |
| payment_intent_id | VARCHAR(255) | NOT NULL |
| txn_ref | VARCHAR(64) | NOT NULL, UNIQUE (`V21` outbound attempt reference) |
| gateway_txn_ref | VARCHAR(255) | NULL, UNIQUE (`V21` gateway's own transaction number) |
| gateway_response | JSON | NULL |
| amount | DECIMAL(10,2) | NOT NULL DEFAULT 0.00 |
| method | ENUM(...) | `PaymentMethod` |
| status | ENUM(...) | `PaymentStatus` |
| status_reason / last_error | VARCHAR / TEXT | NULL |
| seat_snapshot | TEXT | JSON array of paid seat IDs (`V16`) |
| paid_reservation_code | VARCHAR(20) | Generated column (`IF(status='PAID', reservation_code, NULL)`), UNIQUE (`V21`) |
| checked_at / paid_at | DATETIME | `V17` + `ck_payment_paid_at` |

---

## 6. Marketing & Events (`V4`, `V6`, `V11`, `V19`, `V20`)

- **vouchers** & **user_voucher**: optimistic lock `version`, `VoucherStatus` (`V11` `PENDING_APPROVAL`, `V20` `ARCHIVED`), `is_claimed` differentiates wallet claims from direct-code redemptions (`V25`), `BR-05`.
- **outbox** & **processed_event**: transactional outbox (`PENDING`/`SENT`/`FAILED`/`DEAD`, `attempts`, `next_retry_at`, `V19`) + idempotent consumer table.
- **audit_log**: AOP `@AuditLog` append-only trail (`trg_audit_log_no_update`/`no_delete`) + cryptographic SHA-256 hash chain (`prev_hash`, `entry_hash`, `V29`).

---

## 7. Security, AI ML & Storage Migrations (`V26`–`V30`)

| Migration | Nội dung chính |
| --- | --- |
| `V26__restrict_financial_fks.sql` | Chuyển FK tài chính/lịch sử (`reservation`, `ticket`, `showtime`) sang `ON DELETE RESTRICT` bảo vệ `BR-11`. |
| `V27__cinema_anomaly_flags.sql` | Bảng `cinema_anomaly_flags` lưu cờ bất thường (scalper/voucher-abuse) do `CinemaAnomalyDetector` tạo. |
| `V28__rs256_jwks_and_totp_mfa.sql` | Bảng `jwk_keys` (private key mã hóa AES-256-GCM qua `SecretEnvelope`), `user_totp_secrets`, `user_totp_backup_codes` (SHA-256). |
| `V29__audit_log_hash_chain.sql` | Thêm `prev_hash`, `entry_hash` (`VARCHAR(64)`) và index vào `audit_log`. |
| `V30__payment_method_vietqr.sql` | Bổ sung `VIETQR` vào ENUM `payment.method`. |
