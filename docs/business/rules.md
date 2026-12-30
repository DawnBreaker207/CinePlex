# CinePlex Business Rules (`docs/business/rules.md`)

> Single plain-language registry of all mandatory business rules (`BR-xx`) and high-level domain states; technical implementations link here by rule ID.

## 1. Business Rules Matrix (`BR-01`..`BR-15`)

| ID | Rule | Linked UC | Tier | Code Status |
| --- | --- | --- | --- | --- |
| `BR-01` | **Soft Seat Hold TTL:** Unpaid seat holds expire automatically after **15 minutes**; applying a voucher synchronizes the seat lock expiry with the reservation expiry. | `UC-05`, `UC-06` | Core | Verified |
| `BR-02` | **No Double-Booking or Duplicate Payment:** A seat in a showtime can be sold at most once (`winners == 1`); payment creation is idempotent and fails closed (`503`) if distributed locks are unavailable. | `UC-05`, `UC-07` | Core | Verified |
| `BR-03` | **Two-Step Refund Control:** Paid bookings that are canceled or fail fulfillment enter refund-pending and require explicit Finance approval or rejection. | `UC-08`, `UC-14` | Core | Verified |
| `BR-04` | **Login Brute-Force Lockout:** Consecutive failed login attempts beyond the threshold temporarily lock both account and IP address. | `UC-04` | Security | Verified |
| `BR-05` | **Voucher Validity & Maker-Checker:** Vouchers apply only within their valid date window, with remaining quota, meeting minimum order value, and after two-person approval for high discounts. | `UC-06`, `UC-13` | Core | Verified |
| `BR-06` | **Booking Ownership:** Customers may view, restore, pay for, or cancel only their own reservations (admins/staff follow role rules). | `UC-05`..`UC-08` | Security | Verified |
| `BR-07` | **Pagination Bounds:** All paginated list queries are capped at **100 items per page**. | `UC-01`, `UC-11`, `UC-14` | Core | Verified |
| `BR-08` | **Upload Signature Validation:** Uploaded images must pass binary magic-byte verification, never trusting file extensions alone. | `UC-11`, `UC-19` | Security | Verified |
| `BR-09` | **Online Cutoff & Showtime Visibility:** Online booking closes **15 minutes before** showtime; customer views hide canceled or past-cutoff showtimes, dim sold-out upcoming showtimes, and auto-select the nearest future date with showtimes if today has none left. | `UC-03`, `UC-05` | Core | Verified |
| `BR-10` | **Counter Sale & Check-In Windows:** Gate check-in runs from **30 minutes before** to **20 minutes after** showtime start. Counter sales run up to **20 minutes after** start, must reject canceled showtimes or seats currently held online, and must always record a matching payment. | `UC-09`, `UC-10` | Operations | Verified |
| `BR-11` | **Soft-Delete History Preservation:** Deleting movies, theaters, rooms, seat templates, or articles marks them inactive; showtimes become canceled; vouchers become archived. Historical tickets and transactions are never cascade-deleted. | `UC-11`..`UC-13` | Core | Verified |
| `BR-12` | **Display-to-Gateway Price Parity:** Checkout totals reflect exact seat types (`NORMAL`, `VIP`, `COUPLE`), server-side combos, and voucher discounts, and match the server-side quote sent to the payment gateway. | `UC-06`, `UC-07` | Core | Verified |
| `BR-13` | **Campaign Per-User Quota:** Vouchers grouped under a holiday campaign enforce a shared per-user limit across all vouchers in that campaign. | `UC-06`, `UC-17` | Growth | Verified |
| `BR-14` | **Dynamic Pricing Snapshot:** Seat prices are calculated by seat-type base prices plus active time/day rules and frozen at ticket/showtime purchase time so later rule edits never alter paid tickets. | `UC-05`, `UC-18` | Growth | Verified |
| `BR-15` | **Decree 13 Account Anonymization:** Self-deleting a customer account anonymizes user and historical booking/combo PII while preserving financial ledger amounts and seat records. | `UC-19` | Compliance | Verified |

## 2. Plain-Language Domain States

Detailed technical guards and DB constraints live in [state-machine.md](../architecture/state-machine.md).

| Entity | States | Meaning |
| --- | --- | --- |
| **Showtime** | `ACTIVE`, `CANCELED` | `ACTIVE` is sellable within cutoff windows; `CANCELED` stops all sales and triggers refunds for paid orders |
| **Seat** | `AVAILABLE`, `HOLD` (temporary), `BOOKED` | `HOLD` exists only for 15 minutes during active checkout; `BOOKED` is permanent once paid |
| **Reservation** | `PENDING`, `CONFIRMED`, `CANCELED`, `FAILED`, `EXPIRED` | `CONFIRMED` means tickets are issued and paid; unpaid holds transition to `EXPIRED` automatically |
| **Payment** | `PENDING`, `PAID`, `FAILED`, `CANCELED`, `REFUND_PENDING`, `REFUNDED` | Tracks gateway capture and two-step refund lifecycle (`BR-03`) |
| **Voucher** | `SCHEDULED`, `ACTIVE`, `PAUSED`, `EXPIRED`, `EXHAUSTED`, `PENDING_APPROVAL`, `ARCHIVED` | `PENDING_APPROVAL` awaits maker-checker sign-off; `ARCHIVED` is soft-deleted |
