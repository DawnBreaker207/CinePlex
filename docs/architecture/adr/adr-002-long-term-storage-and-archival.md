# ADR-002: Long-Term Storage & Archival Architecture (5–10 Years)

> Four-tier Hot / Warm / Cold / Backup-PITR storage architecture, 37-table lifecycle matrix, and immutable snapshot archival flow.

| Field | Value |
| --- | --- |
| Document | `docs/architecture/adr/adr-002-long-term-storage-and-archival.md` |
| Date | 2026-12-29 |
| Related | [adr-001-db-scale-redesign-100m.md](./adr-001-db-scale-redesign-100m.md), [archive-cold-export.ps1](../../../infra/scripts/archive-cold-export.ps1) |

## 1. 4-Tier Storage Architecture (Hot / Warm / Cold / Backup-PITR)

```mermaid
flowchart LR
  OLTP[(Hot: MySQL 8.4 SSD<br/>0 - 12 months)] -->|Read Replica / Partition| WARM[(Warm: MySQL Partitioned<br/>1 - 3 years)]
  WARM -->|Monthly Export + Verify SHA-256| COLD[(Cold Archive: S3 / SeaweedFS<br/>Parquet/JSONL.gz, 3 - 10 years)]
  OLTP -->|Daily Snapshot + Binlog Stream| PITR[(Backup & PITR: S3<br/>Point-in-time recovery)]
```

| Tier | Retention | Infrastructure | Purpose |
| --- | --- | --- | --- |
| **Hot** | `0 – 12 months` | MySQL 8.4 Primary SSD | OLTP ticket booking, recent lookups, refunds, `daily_revenue_rollup` |
| **Warm** | `1 – 3 years` | MySQL Partitioned / Read Replica | Multi-year reporting, customer history, AI/ML training |
| **Cold (Legal Archive)** | `3 – 10 years` | S3 / SeaweedFS (`Parquet Zstd` or `JSONL.gz` + `manifest.sha256`) | Accounting/tax ledger retention (5–10 years) & `audit_log` hash chain |
| **Backup & PITR** | `30 – 90 days` (daily + binlog) | Dedicated S3 Bucket | Disaster recovery / second-level point-in-time restore |

## 2. Lifecycle Matrix Across All 37 CinePlex Tables

| Data Group | Tables | Policy |
| --- | --- | --- |
| **Financial Ledger & Audit (5–10 years)** | `reservation (CONFIRMED/REFUNDED)`, `ticket`, `payment` *(JSON scrubbed > 90d)*, `combo_orders`, `combo_order_items`, `reservation_combos`, `daily_revenue_rollup`, `audit_log` | Keep 1–3 years in MySQL, then export monthly to Cold Archive + verify SHA-256 before dropping partition |
| **Operational Ephemeral State (`DataRetentionScheduler`)** | `seat_instance (AVAILABLE)` (> 7d), `outbox (SENT)` / `processed_events` / `refresh_token` (> 30d), `reservation (EXPIRED/CANCELED)` / unused `user_voucher` / `payment.gateway_response` & `seat_snapshot` (> 90d) | Nightly chunked purge (`500` rows/chunk); no Cold Archive needed |
| **Catalog & Configuration (retained permanently in MySQL)** | `movie`, `theater`, `room`, `seat_template`, `combos`, `campaigns`, `vouchers`, `pricing_rules`, `seat_base_prices`, `users`, `roles`, `admin_permissions`, `jwk_keys` | Small footprint (< 100 MB); use soft-delete (`is_active = false` / `ARCHIVED`) |

## 3. Immutable Snapshot Principle (10-Year Self-Contained Records)

Historical records must remain readable even if master tables (`movie`, `theater`, `room`, `seat_template`) are renamed or deactivated:
- **Already persisted in OLTP (`V5` + `V18`):** `ticket.price`, `ticket.seat_label`, `reservation.total_amount`, `reservation.combo_amount`, `reservation.discount_amount`, `reservation_combos.unit_price`.
- **On Cold Archive export ([archive-cold-export.ps1](../../../infra/scripts/archive-cold-export.ps1)):** denormalize `movie_title`, `theater_name`, `room_name`, `show_date`, and `show_time` into exported records so they remain self-contained for 5–10 years without joining master tables.

## 4. Archive -> Verify -> Drop Partition -> Restore Flow

1. **Monthly Export (`YYYY-MM`):** export `audit_log` and financial records (`reservation` + `ticket` + `payment` + `movie/theater/room` snapshots) into compressed archives with `manifest.sha256` and `manifest.json`.
2. **Preserve `audit_log` SHA-256 Chain:** before `DROP PARTITION pYYYY_MM`, record `min_id`, `max_id`, `row_count`, `first_prev_hash`, and **`last_entry_hash`** in `manifest.json` (and durable checkpoint). `AuditLogService.verifyChain()` anchors hot-table verification against the archived `last_entry_hash`.
3. **Upload & Verify Before Purge:** upload to SeaweedFS/S3 and run `-VerifyOnly` to confirm 100% checksum match before executing `DROP PARTITION`.
4. **Historical Lookup (> 1–3 years):** UI/API queries default to 1 year in MySQL to keep latency `< 10 ms`; older lookups query archived `year/month` files (via DuckDB / Athena over S3 Parquet).
