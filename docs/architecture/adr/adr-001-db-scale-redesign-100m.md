# ADR-001: Database Redesign for 10M–100M Scale (`V18`)

> Accepted and applied database architecture decision record (`V18`) eliminating scale bottlenecks, write amplification, and bloat up to 100M reservations.

| Field | Value |
| --- | --- |
| Status | **Accepted & Applied (`V18`)** |
| Date | 2026-12-29 |
| Related | [scale-10m-100m-benchmark-and-partitioning.md](../../operations/scale-10m-100m-benchmark-and-partitioning.md) |

## 1. Context

At **10M–100M `reservation` rows**, downstream tables grow multiplicatively:
- **`seat_instance`**: ~`5x R` (**50M–500M rows** — largest table in the DB).
- **`audit_log`**: ~`4.5x R` (**45M–450M rows**, **~180–270 GB** — largest disk/RAM consumer if unarchived).
- **`ticket`**: ~`2.2x R` (**22M–220M rows**).
- **`payment`**: ~`1.3x R` (**13M–130M rows**).

Auditing `V1..V17` uncovered **7 structural DB bottlenecks** blocking long-term scale:

| # | Original Issue (`V1..V17`) | Risk at 10M–100M | Applied Solution (`V18` + App) |
| --- | --- | --- | --- |
| 1 | `ticket` lacked `seat_label` snapshot | Cannot archive old `seat_instance` rows while retaining seat labels | Added `ticket.seat_label VARCHAR(16)`, backfilled, and populated on new ticket creation |
| 2 | `payment` joined only via `VARCHAR(20) reservation_code`, mismatched `DECIMAL(10,2)` | 2–3x higher index CPU/RAM, 100M VND ceiling | Added `payment.reservation_id BIGINT` + index + backfill + dual-write; upgraded amounts to `DECIMAL(12,2)` |
| 3 | `seat_instance` lacked `show_date` and used `ON DELETE CASCADE` | No direct partition pruning; hard deletes could cascade-lock millions of rows | Added `seat_instance.show_date` + index + backfill; hardened FKs to **`ON DELETE RESTRICT`** |
| 4 | `audit_log` PK was `(id)` only, plus low-cardinality `idx_audit_status` | Blocked MySQL `RANGE COLUMNS (created_at)` partitioning; write amplification | Upgraded PK to **`PRIMARY KEY (id, created_at)`**; dropped `idx_audit_status` and `idx_audit_created` |
| 5 | 5 redundant indexes left from `V5/V6` | Write amplification and wasted InnoDB buffer pool | Dropped `idx_reservation_status`, `idx_reservation_user_id`, `idx_payment_status`, `idx_audit_created`, `idx_audit_status` |
| 6 | Mixed `ENUM`/`TIMESTAMP` with `VARCHAR`/`DATETIME` | `ENUM` triggers metadata locks/rebuilds at 100M rows; `TIMESTAMP` hits 2038 limit | Standardized `reservation`, `payment`, `seat_instance` to `VARCHAR(24)` (preserving `CHECK`); standardized `TIMESTAMP` -> `DATETIME` |
| 7 | `DashboardRepository` joined 5 raw tables | `O(N)` degradation as `payment` grows to 13M–130M rows | Wired `DashboardServiceImpl.getMetrics()` to `getTotalRevenueFromRollup(...)` (`< today` rollup + `today` live) |

## 2. Operational Notes

- On large production datasets (> 5M rows), **never** run heavy `ALTER TABLE` statements directly during peak traffic — use **`gh-ost` / `pt-online-schema-change`**.
- When `audit_log` > 10M or `seat_instance` > 20M rows, enable monthly `RANGE COLUMNS (created_at)` partitioning and archival per [scale-10m-100m-benchmark-and-partitioning.md](../../operations/scale-10m-100m-benchmark-and-partitioning.md).
- After verifying 100% of production `payment` writes populate `reservation_id`, a follow-up `V19` contract migration can enforce `NOT NULL` + `FK fk_payment_reservation`.

## 3. Fan-Out Reduction & Future `sparse seat_instance`

### 3.1. Removed `OUTBOX_PUBLISHED` from `audit_log`
- `OutboxBatchProcessor` previously wrote a permanent `audit_log` row for **every** published outbox message (`OUTBOX_PUBLISHED`), inflating `audit_log` by ~20–40% even though `outbox.status = 'SENT'` already persists for 30 days.
- Only `OUTBOX_FAILED` (permanent delivery failures) and business/financial/security events are now audited.

### 3.2. Future `sparse seat_instance` Option (Only Above 50M Rows)
- **Current (eager):** pre-inserts ~`140` `seat_instance` rows when an admin creates a showtime — simple, fast, and stable up to ~`50M` rows (`R ≈ 10M`).
- **Future (sparse, above 50M–100M rows):**
  1. Skip pre-inserting `seat_instance` on showtime creation; **insert `seat_instance` lazily** on first hold/purchase using `UNIQUE KEY uk_seat_showtime (showtime_id, seat_template_id)` for race safety.
  2. Flip `SeatReadQueryService.findSeatsFast(showtimeId)` to `FROM seat_template st JOIN showtime s ... LEFT JOIN seat_instance si ...`.
  3. Missing `si` rows default to `AVAILABLE` priced via `seat_base_prices` + `pricing_rules` (`TwoTierCache`).
  4. **Trade-off:** cuts `~50–70%` of `seat_instance` storage on low-occupancy showtimes, at the cost of moving contention from `UPDATE` to `INSERT ... ON DUPLICATE KEY` (requiring `SeatHoldLuaRaceIT` + DB race re-verification).

## 4. DB Anti-Bloat Checklist (6 PR Review Rules)

1. **Purge expired `AVAILABLE` seats (`DataRetentionScheduler`)**: batch-delete `seat_instance` where `status='AVAILABLE'`, `show_date < today - 7d`, and `NOT EXISTS ticket` — trims ~55% of the largest table without switching to sparse writes.
2. **Scrub aged reconciliation payloads (`SET NULL`)**: after `90 days` (past bank dispute windows), set `payment.gateway_response = NULL` and `payment.seat_snapshot = NULL` — preserves financial ledger rows while preventing 100+ GB JSON/TEXT bloat.
3. **Keep `audit_log` lean**: never log high-frequency technical heartbeats (`OUTBOX_PUBLISHED`), store field diffs rather than full entity JSON, and partition monthly + export Parquet to S3/SeaweedFS after 12 months.
4. **InnoDB Secondary Index discipline**: Tier-1 tables (> 10M rows) allow at most 2–4 `EXPLAIN`-proven secondary indexes; ban low-cardinality single-column indexes (every InnoDB secondary index duplicates the PK).
5. **TTL on ephemeral states**: batch-purge `outbox(SENT)`, `processed_events`, `refresh_token` (> 30d), `reservation(EXPIRED/CANCELED)`, and unused expired `user_voucher` (> 90d).
6. **Compact types & external media**: avoid oversized `VARCHAR(255)` on indexed keys; store all images/files in S3/SeaweedFS/Cloudinary, never BLOB/base64 in MySQL.
