# Customer Booking & Payment (`docs/business/booking-and-payment.md`)

> Core customer revenue flow covering real-time seat selection, combo add-ons, vouchers, online payments, and cancellations/refunds.

## `UC-05`: View Seat Map & Real-Time Seat Hold

- **Actor:** Customer (`USER`).
- **Preconditions:** Showtime is `ACTIVE`, more than 15 minutes before start (`BR-09`), and user is authenticated.
- **Main Flow:**
  1. Customer opens `/reservation` for a chosen showtime.
  2. System initializes a draft booking session (`PENDING`), loads current seat statuses and prices, and subscribes to live seat updates.
  3. Customer selects up to **8 seats** (or requests smart adjacent seat suggestions) and confirms seat hold.
  4. System atomically locks the selected seats for **15 minutes** (`BR-01`, `BR-02`), starts a single countdown timer, and broadcasts the hold to other viewers.
- **Outcome:** Seats remain exclusively reserved for the customer until payment succeeds or the 15-minute hold expires.
- **Exceptions & Rejection Reasons:**

| Condition | User-Facing Outcome |
| --- | --- |
| Showtime is `CANCELED` or within 15m of start (`BR-09`) | Booking rejected ("Showtime is closed for online booking") |
| Selected seat was just held or booked by another user (`BR-02`) | Atomic lock rejected ("Seat is no longer available"); live map removes seat and recalculates total |
| Customer selects more than 8 seats | 9th seat blocked with warning toast |
| Hold expires before payment (`BR-01`) | Seats are released automatically and reservation moves to `EXPIRED` |

## `UC-06`: Select Combos & Apply Voucher

- **Actor:** Customer (`USER`).
- **Preconditions:** Customer owns an active `PENDING` reservation with held seats (`BR-06`).
- **Main Flow:**
  1. Customer optionally adds concession combos with quantity steppers (or clicks **Skip**).
  2. Customer optionally enters a voucher code and clicks **Apply**.
  3. System validates the voucher window, minimum order value, stock, per-user limit, and campaign quota (`BR-05`, `BR-13`), then freezes the discounted total and extends/syncs the seat lock TTL (`BR-01`, `BR-12`).
- **Outcome:** Summary sidebar displays exact seat subtotal, combo subtotal, discount, and final payable amount.
- **Exceptions & Rejection Reasons:**

| Condition | User-Facing Outcome |
| --- | --- |
| Voucher code not found, inactive, or expired (`BR-05`) | Inline 1-line error under voucher input ("Voucher is invalid or expired") |
| Order subtotal below voucher minimum | Inline error ("Minimum order value not met") |
| User or campaign quota exhausted (`BR-05`, `BR-13`) | Inline error ("Voucher usage limit reached") |

## `UC-07`: Pay Online & Receive E-Ticket

- **Actor:** Customer (`USER`).
- **Preconditions:** Active `PENDING` hold with TTL > 0 (`BR-01`) and valid server-side quote (`BR-12`).
- **Main Flow:**
  1. Customer selects a payment method (**VNPay**, **MoMo**, **VietQR**, or **Mock** in `dev/local`) and clicks **Pay Now**.
  2. System locks duplicate submissions (`I2`), verifies hold TTL, creates a `PENDING` payment attempt using the server-side quote (ignoring any client amount), and redirects or displays the VietQR code.
  3. On payment gateway confirmation, the system verifies the signature and captured amount, marks payment `PAID`, books seats permanently, issues e-tickets, clears the hold lock, and queues confirmation email/PDF generation.
- **Outcome:** Customer lands on `/paymentResult` with an e-ticket barcode and reservation code.
- **Exceptions & Rejection Reasons:**

| Condition | User-Facing Outcome |
| --- | --- |
| Hold expired before payment creation | `409 Conflict` ("Reservation hold expired") |
| Duplicate payment click (`BR-02`) | `409 Conflict` or reuses open `PENDING` attempt without charging twice |
| Distributed lock Redis unavailable (`BR-02`) | `503 Service Unavailable` (fail-closed, no payment created) |
| Gateway callback not yet received on redirect | Screen shows `"Confirming payment..."` and polls safely before reporting status |
| Captured amount mismatches quote or seats lost | Reservation marked `FAILED` and automatic `REFUND_PENDING` created (`BR-03`) |

## `UC-08`: View Booking History, Cancel & Request Refund

- **Actor:** Customer (`USER`).
- **Preconditions:** Authenticated customer viewing `/profile` (`BR-06`).
- **Main Flow:**
  1. Customer filters bookings (`PENDING`, `CONFIRMED`, `CANCELED`) and opens a ticket-stub modal.
  2. For a `PENDING` booking, customer clicks **Cancel** to immediately release held seats and restore any claimed voucher.
  3. If a `CONFIRMED` booking is affected by a canceled showtime or eligible refund, payment enters `REFUND_PENDING` for Finance review (`BR-03`).
- **Outcome:** Seat locks are released cleanly and booking/refund statuses stay accurate.
- **Exceptions:** Attempting to cancel another user's booking is rejected (`403 Forbidden`, `BR-06`); direct cancellation of an already `CONFIRMED` booking via the pending-cancel endpoint is rejected (`409 Conflict`).
