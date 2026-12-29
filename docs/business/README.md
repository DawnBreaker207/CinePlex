# CinePlex Business Specification (`docs/business/README.md`)

> Plain-language business source of truth for project owners, product managers, QA, and AI agents (no SQL, class names, or code details).

Technical implementations in `docs/architecture/` and `docs/api/` reference rules and capabilities here by ID (`UC-xx`, `BR-xx`).

## 1. Reading Order

| If You Want to Understand | Read |
| --- | --- |
| Business rules (`BR-01`..`BR-15`) & status definitions | [rules.md](./rules.md) |
| Customer booking, seat holds, combos, vouchers & online payment | [booking-and-payment.md](./booking-and-payment.md) |
| Box-office counter sales, combo pickup, paper ticket collect & gate check-in | [box-office-and-operations.md](./box-office-and-operations.md) |
| Movies, theaters, rooms, seat editor, showtimes, campaigns & dynamic pricing | [catalog-and-pricing.md](./catalog-and-pricing.md) |
| Accounts, 2FA, Decree 13 privacy, finance refunds, reporting, AI & NFRs | [identity-and-non-functional.md](./identity-and-non-functional.md) |

## 2. File Map

| File | Scope | Tier |
| --- | --- | --- |
| [rules.md](./rules.md) | Mandatory business rules (`BR-xx`) & plain-language lifecycle states | Core |
| [booking-and-payment.md](./booking-and-payment.md) | `UC-05`..`UC-08`: seat map, soft hold, combos, vouchers, online checkout, refunds | Core |
| [box-office-and-operations.md](./box-office-and-operations.md) | `UC-09`, `UC-10`, `UC-15`, `UC-16`: counter sale, check-in, combo pickup, paper collect | Operations |
| [catalog-and-pricing.md](./catalog-and-pricing.md) | `UC-01`..`UC-03`, `UC-11`..`UC-13`, `UC-17`, `UC-18`: catalog, rooms, showtimes, pricing | Core |
| [identity-and-non-functional.md](./identity-and-non-functional.md) | `UC-04`, `UC-14`, `UC-19`, `UC-20`: auth, privacy, reporting, read-only AI, NFRs | Core & Security |

## 3. Actors

| Actor | Role | Primary Responsibilities |
| --- | --- | --- |
| **Guest** | Unauthenticated visitor | Browse movies, details, theaters, showtimes, and public promotions |
| **Customer (`USER`)** | Registered movie-goer | Hold seats in real time, apply combos/vouchers, pay online, manage bookings, profile, 2FA, and privacy |
| **Box-Office Staff (`STAFF`)** | Counter & gate operator | Sell counter tickets/combos, confirm paper ticket/combo pickups, scan QR check-ins, view daily box-office summary |
| **Theater Manager (`MANAGER`)** | Cinema operations lead | Manage movies, theaters, rooms, showtimes, vouchers, campaigns, dynamic pricing, dashboards, and read-only AI insights |
| **Admin / Owner (`ADMIN` / `OWNER`)** | System & finance authority | Lock/unlock users, approve/reject refunds, verify audit chain, grant/revoke permissions (`OWNER`) |
| **Automated System** | Background jobs | Expire unpaid holds (`BR-01`), reconcile invariants, roll up daily revenue, purge stale ephemeral data |

## 4. Ubiquitous Language (Glossary)

| Term | Meaning |
| --- | --- |
| **Soft Hold (`HOLD`)** | Temporary 15-minute exclusive reservation on one or more seats while the customer completes checkout |
| **Booked (`BOOKED`)** | Permanently sold seat backed by a confirmed reservation and issued ticket |
| **Reservation vs Ticket** | A **Reservation** is the customer order (`CP-YYMMDD-XXXXXX`); a **Ticket** is the individual seat pass inside that order |
| **Check-In** | Gate entry validation when a customer enters the auditorium (`-30m .. +20m` around showtime) |
| **Collect (Pickup)** | Handing over physical paper tickets or prepaid concession combos at the counter (tracked separately from gate check-in) |
| **Online Cutoff Window** | Online booking closes **15 minutes before** showtime start (`BR-09`) |
| **Counter Grace Window** | Box-office counter sales remain open until **20 minutes after** showtime start (`BR-10`) |
| **Maker-Checker** | Two-person control requiring a second authorized manager/owner to approve high-discount vouchers (`BR-05`) |
| **Soft Delete** | Deactivating records (`isActive = false`, `CANCELED`, or `ARCHIVED`) so historical tickets and financial ledgers never break (`BR-11`) |
| **Daily Rollup** | Pre-aggregated daily revenue summary used for historical dashboard queries alongside live today figures |

## 5. Deferred & Blocked Backlog (`BL-08`..`BL-14`)

Features below are intentionally deferred or blocked externally and are **not** active capabilities (`BL-01`..`BL-07` and `BL-12` are already live and documented as `UC-xx`):

- **`BL-08` Loyalty Points & Rewards** — *Deferred (product model not finalized)*.
- **`BL-09` Paid Membership Tiers** — *Deferred*.
- **`BL-10` Virtual Waiting Room for Blockbusters** — *Deferred*.
- **`BL-11` Sold-Out Waitlist** — *Deferred*.
- **`BL-13` Unified Cashflow Ledger** — *Deferred*.
- **`BL-14` VAT E-Invoicing** — *Blocked-external (requires e-invoice vendor contract and tax-authority registration)*.
