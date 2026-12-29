# CinePlex Business Specification (`docs/business/user-story.md`)

> Follows the standard structure in [docs.md](../agent/rules/docs.md) §4. No class names, table names, or SQL appear in business descriptions.

## 1. Goal

CinePlex enables guests to browse movies and showtimes, authenticated users to book seats on a real-time seat map and pay online, box-office staff to sell counter tickets and scan QR check-ins, and administrators to manage movies, theaters, schedules, vouchers, refunds, and revenue reports.

## 2. Capabilities (`UC-xx`)

### Guest
- **`UC-01` Browse Movies**: View now-showing and upcoming movies, and filter/search by title.
- **`UC-02` View Movie Details**: View synopsis, duration, genres, trailer, and reviews.
- **`UC-03` Browse Showtimes by Theater & Date**: Select a theater and date to view available showtimes and remaining seat counts.

### Authenticated User
- **`UC-04` Register, Verify Email & Sign In**: Create an account, verify via email, sign in, and silently refresh sessions.
- **`UC-05` View Seat Map & Real-Time Seat Hold**: Open a showtime's seat map, select single/couple seats, and observe other users' seat changes in real time.
- **`UC-06` Apply Voucher**: Enter a valid voucher code to recalculate the order total before payment. *(Note: combo selection was hidden from online checkout until server-side combo persistence and pricing were implemented.)*
- **`UC-07` Pay & Receive E-Ticket**: Pay via VNPay/MoMo/VietQR/Mock; upon confirmation, receive an e-ticket with a barcode/QR code.
- **`UC-08` View Booking History & Cancel**: View upcoming/past bookings and submit eligible cancellation requests.

### Box-Office & Check-In Staff
- **`UC-09` Counter Sale**: Select a showtime and seats directly on the POS seat map, collect cash/card/transfer, and issue tickets immediately.
- **`UC-10` Ticket Check-In**: Scan a QR/barcode via camera or enter a reservation code manually to validate and check in tickets.

### Admin & Finance
- **`UC-11` Manage Movies & Articles**: Create, edit, and soft-delete movies (with TMDB metadata autofill) and manage news/promotion articles.
- **`UC-12` Manage Theaters, Rooms & Seat Maps**: Configure theaters, screening rooms, and seat layouts (Standard, VIP, Couple, Wheelchair).
- **`UC-13` Manage Showtimes & Vouchers**: Schedule showtimes by room/time and create/approve vouchers (two-person maker-checker workflow).
- **`UC-14` Process Refunds & View Reports**: Finance staff approve/reject refund requests; admins view revenue dashboards and export reports.

## 3. Core Business Rules (`BR-xx`)

- **`BR-01` Soft Seat Hold TTL**: Seats are held for up to **15 minutes**; unpaid holds automatically expire and release seats. Applying a voucher during a hold synchronizes the seat lock TTL with the reservation expiry.
- **`BR-02` No Double-Booking or Duplicate Payment**: A seat in a given showtime can never be sold twice; each payment creation request is idempotent (blocking double-submits). If distributed lock infrastructure fails, new payment creation is rejected fail-closed.
- **`BR-03` Two-Step Refund Control**: Canceling a paid reservation moves it to refund-pending, requiring explicit Finance approval or rejection.
- **`BR-04` Login Brute-Force Lockout**: Consecutive failed password attempts beyond the threshold temporarily lock login.
- **`BR-05` Voucher Validity & Maker-Checker**: Vouchers are valid only within their start/end window, with remaining quota, meeting minimum order value, and after maker-checker approval.
- **`BR-06` Booking Ownership**: Users can view, resume, or cancel only their own reservations (except authorized admins).
- **`BR-07` Pagination Bounds**: All paginated endpoints are capped at **100 items per page**.
- **`BR-08` Upload File Signature Check**: Uploaded poster/thumbnail files must pass magic-byte image signature verification rather than trusting file extensions.
- **`BR-09` Online Booking Cutoff & Showtime Visibility**: Online booking closes **15 minutes before showtime**. Customer-facing channels hide canceled or past-cutoff showtimes; upcoming sold-out showtimes appear dimmed with a sold-out badge. Movies are classified as now-showing if past release date with at least one upcoming showtime; if today has no remaining showtimes, the schedule auto-selects the nearest future date with showtimes. Admin views retain past showtimes for lookup.
- **`BR-10` Counter Sale & Check-In Windows**: Check-in opens **30 minutes before** and closes **20 minutes after** showtime start. Counter sales are permitted up to **20 minutes after** showtime start, but must reject canceled showtimes or seats currently held online. Every counter sale records a matching payment so revenue reports reconcile with tickets sold.
- **`BR-11` Soft-Delete History Preservation**: Deleting movies, theaters, rooms, seat templates, or articles marks them inactive; showtimes move to canceled; vouchers move to archived. Hard deletes that break ticket/transaction history are forbidden.
- **`BR-12` Display-to-Gateway Price Parity**: Prices shown at every checkout step must reflect exact seat types (Standard, VIP, Couple), apply exact voucher discounts, and match the server-side quote sent to the payment gateway.

## 4. Gaps vs Code (Historical Audit Notes)

The following historical gaps were recorded during the initial audit and addressed by the domain-sync roadmap:
- Legacy screens showed a client-side Combo step before server-side combo persistence/pricing existed (`BR-12` -> temporarily hidden under `UC-06`, later resolved by `BL-01`).
- Legacy counter sales lacked payment records and online hold conflict checks (`BR-10`).
- Legacy showtime queries exposed canceled/past-cutoff showtimes (`BR-09`), sorted descending, and some delete flows used hard deletes (`BR-11`).
- Enum/field mismatches between server and UI were aligned to [database-schema.md](../architecture/database-schema.md) and [endpoints.md](../api/endpoints.md).
- Operational note: camera scanning in `UC-10` relies on the browser `BarcodeDetector` API (supported on Chrome/Edge); unsupported browsers fall back to manual code entry.

## 5. Feature Backlog & Progress

> Updated 2026-12-29 after completing Batches A–D on `feat/campaign-pricing` (following `feat/combo-counter-collect` `d83314b5`). Technical specifications and reference comparisons are archived in [campaign-and-dynamic-pricing-plan.md](../archive/campaign-and-dynamic-pricing-plan.md) §6.

### Group A — Reference-Aligned Features
- **`BL-01` End-to-End Combos (P1)** — **Completed**: Combo catalog admin, counter combo sales, pickup queue collection, and online checkout combo step (`BR-12`).
- **`BL-02` Paper Ticket Pickup & Counter Lookup (P1)** — **Completed**: Separate paper-ticket pickup confirmation from check-in, single-ticket lookup, and daily counter summary.
- **`BL-03` Holiday Campaigns (P2)** — **Implemented**: Shared campaign schedule grouping vouchers and promotional articles *(advanced per-account anti-hoarding refinements deferred)*.
- **`BL-04` Dynamic Pricing Rules (P2)** — **Implemented**: Seat-type base pricing, day/time-window adjustments, and quote preview.
- **`BL-05` Self-Service Password Change & Transaction History (P2)** — **Completed**: Integrated into user profile.
- **`BL-06` Personal Data Protection & Notification Preferences (P2)** — **Completed**: Consent term versioning, self-service account anonymization (Decree 13/2023/ND-CP), and optional notification toggles.
- **`BL-07` Room Builder & Advanced Seat Editor (P3)** — **Core Implemented**: Room templates, cloning, couple-seat merge/split *(bulk row/column quick toolbar deferred)*.

### Group B — Extended Ideas
- **`BL-08` Loyalty Points & Rewards** — *Deferred (product model not finalized)*.
- **`BL-09` Paid Membership Tiers** — *Deferred*.
- **`BL-10` Virtual Waiting Room for Hot Releases** — *Deferred*.
- **`BL-11` Sold-Out Waitlist** — *Deferred*.
- **`BL-12` Adjacent Seat Suggestions & Single-Seat Gap Warning** — **Core Implemented**: Smart adjacent seat-group suggestions and orphan single-seat detection.
- **`BL-13` Unified Cashflow Ledger** — *Deferred*.
- **`BL-14` VAT E-Invoicing** — *Blocked-external (requires e-invoice vendor contract and tax-authority registration)*.

### Group C — Existing CinePlex Strengths (Retained Context)
All `BL-xx` work preserves existing platform capabilities: multi-factor authentication (TOTP), dual account+IP login lockouts, live payment integrations (VNPay, MoMo, VietQR), two-step refund approval, read-only AI assistant with anomaly alerts, and multi-theater/room management.
