# CinePlex State Machines (`state-machine.md`)

> Single source of truth for domain state transitions across `dawn-booking`, `dawn-cinema`, and `dawn-payment`. Business rule codes (`BR-xx`) and invariants (`I1`–`I4`) are defined in [user-story.md](../business/user-story.md) and [INVARIANTS.md](../security/INVARIANTS.md).

---

## 1. Showtime State Machine (`dawn-cinema`)

Enum: `ShowtimeStatus` (`ACTIVE`, `CANCELED`), stored on `showtime.status`.

| From | To | Trigger | Guard & Side Effects |
|---|---|---|---|
| *(new)* | `ACTIVE` | `POST /api/v1/showtime` | Room & movie exist and `isActive = true`; no overlap in room (`checkNoOverlap` across day boundaries). Snapshots `seat_instance` rows. |
| `ACTIVE` | `CANCELED` | `POST /api/v1/showtime/{id}/cancel` | Updates `status = 'CANCELED'`; publishes `ShowtimeCanceledEvent` via `AfterCommit.run(...)` (`docs/agent/AGENTS.md` #8) to release held/booked seats and flag paid reservations for refund (`BR-03`). |

**Enforcement (`BR-09`, `BR-10`)**:
- Public/client listings (`includePast = false`) exclude `CANCELED` showtimes and showtimes past the 15-minute online cutoff.
- `initReservation`, `holdSeats`, `quoteForPayment`, `confirm`, `CounterSaleServiceImpl.sell`, and `CheckInServiceImpl` reject `CANCELED` showtimes.

---

## 2. Seat State Machine (`dawn-cinema` + Redis Soft Hold)

DB Enum: `SeatStatus` (`AVAILABLE`, `BOOKED`, `RESERVED`) on `seat_instance.status`.  
UI Projection: Redis `seat:lock:<seatId>` is projected as `HOLD` on the client seat map (`SELECTED` is client-local UI state only).

| From | To | Trigger | Guard |
|---|---|---|---|
| `AVAILABLE` | `HOLD` (Redis) | `POST /reservation/seatHold` | `showtime.status = ACTIVE`, within online cutoff (`BR-09`), atomic Redis lock acquired, ownership verified (`BR-06`). |
| `HOLD` (Redis) | `AVAILABLE` | Release / `ExpirationJob` / user deselect | TTL expires (`BR-01`) or reservation canceled/failed (`AfterCommit.run(...)` + SSE broadcast). |
| `AVAILABLE` / `HOLD` (Redis) | `BOOKED` (DB) | `confirm` (Online) or `CounterSaleServiceImpl.sell` (Box office) | CAS `bookSeats` (`WHERE status = 'AVAILABLE'`). Counter sale must also verify no active Redis `seat:lock:*` (`BR-10`). |
| `BOOKED` (DB) | `AVAILABLE` (DB) | `ShowtimeCanceled` / Admin refund cancel | CAS `unbookSeats` (`WHERE status = 'BOOKED'`). |

---

## 3. Reservation State Machine (`dawn-booking`)

DB Enum: `ReservationStatus` (`PENDING`, `CONFIRMED`, `CANCELED`, `FAILED`, `EXPIRED`). *(Note: `REFUNDED` is retired from `ReservationStatus` to keep `ck_reservation_paid_status` consistent; payment refund state lives on `PaymentStatus`.)*

| From | To | Trigger | Required Guards & Side Effects |
|---|---|---|---|
| *(new)* | `PENDING` | `POST /reservation/init` + `POST /reservation/seatHold` | `showtime.status = ACTIVE` and `startTime >= now + 15m` (`BR-09`); `holdSeats` verifies `showtimeId` matches initialized session, locks new seats *before* releasing deselected seats, upserts DB row with `expiredAt = now + HOLD_TIMEOUT`, emits SSE `SEAT_HOLD`. Applying a voucher (`BR-01`, `BR-05`) syncs TTL on **both** reservation hash/DB and `seat:lock:*`. |
| `PENDING` | `CONFIRMED` | `PaymentCompletedEvent` or `POST /reservation/confirm/{code}` | Idempotent if already `CONFIRMED`; `409 CONFLICT` if state `!= PENDING`. Verifies `showtime.status = ACTIVE`, within cutoff, seat locks valid (`seat_snapshot`), and `paidAmount == quotedAmount` (`BR-12`); CAS `bookSeats`, `useVoucher`, Outbox `BOOKING_COMPLETED`, `AfterCommit` SSE + email. On amount/seat/showtime mismatch → marks `FAILED` and enqueues `REFUND_REQUESTED` (`BR-03`). |
| `PENDING` | `CANCELED` | `POST /reservation/{code}/cancel` | Rejects if already `CONFIRMED` (must use refund/cancel flow instead of silent 200); releases Redis locks, CAS `unbookSeats`, releases voucher, SSE `SEAT_RELEASE`, audit log. |
| `PENDING` | `FAILED` | `PaymentFailedEvent` or reconciliation mismatch | Same release cleanup as `CANCELED`. |
| `PENDING` | `EXPIRED` | `ExpirationJob` | Only when `expiredAt < now`; same release cleanup as `CANCELED`. |

### Entry / Box-Office Time Windows (`BR-09`, `BR-10`)
- **Online Booking Cutoff**: `startTime - 15 minutes`.
- **Counter Sale Window**: up to `startTime + 20 minutes` (`ACTIVE` showtime, no Redis seat lock, creates `PAID` `CASH` payment row).
- **Gate Check-In Window**: `[startTime - 30 minutes, startTime + 20 minutes]` on `CONFIRMED` reservation for `ACTIVE` showtime.

---

## 4. Payment State Machine (`dawn-payment`)

Enum: `PaymentStatus` (`PENDING`, `PAID`, `FAILED`, `CANCELED`, `REFUND_PENDING`, `REFUNDED`).  
DB constraints: `uk_payment_txn_ref` (`txn_ref`), `uk_payment_one_paid_per_reservation` (at most 1 `PAID` row per `reservation_code`), `ck_payment_paid_at` (`paid_at IS NULL` for `PENDING`/`FAILED`/`CANCELED`).

| From | To | Trigger | Guard & Side Effects |
|---|---|---|---|
| *(new)* | `PENDING` | `POST /api/v1/payment/create` (`I2` `@DistributedIdempotent(failClosed = true)`) | Hold TTL > 0, `showtime.status = ACTIVE` & within cutoff, seat locks valid (`BR-09`); reuses open `PENDING` attempt or creates new attempt with unique `txn_ref` and `seat_snapshot`. |
| `PENDING` | `PAID` | Gateway callback/IPN or `re-check` (or `CounterSaleServiceImpl.sell` with `method=CASH`) | Signature verified; `amount == existing.amount`; `paid_at` set; enqueues Outbox `PAYMENT_COMPLETED` (`I2`). Duplicate callback is idempotent. |
| `PENDING` | `FAILED` / `CANCELED` | Gateway callback failure / amount mismatch | `paid_at` remains `NULL`; releases reservation via Outbox `PAYMENT_FAILED`. |
| `PAID` | `REFUND_PENDING` | `ShowtimeCanceled` / seat or amount mismatch after payment | Triggered automatically when a `PAID` booking cannot be fulfilled (`BR-03`). |
| `REFUND_PENDING` | `REFUNDED` | `POST /api/v1/payment/refunds/{reservationCode}/approve` | Admin/Finance only (`BR-03`). |
| `REFUND_PENDING` | `PAID` | `POST /api/v1/payment/refunds/{reservationCode}/reject` | Admin/Finance only (`BR-03`). |
