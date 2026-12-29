# Box Office, Counter Ops & Gate Check-In (`docs/business/box-office-and-operations.md`)

> In-theater staff operations covering POS counter ticket sales, standalone combo sales, paper pickup confirmation, and QR gate check-in.

## `UC-09`: Counter Ticket Sale (POS)

- **Actor:** Box-Office Staff (`STAFF` / `MANAGER` / `ADMIN`).
- **Preconditions:** Authenticated staff on `/admin/counter-sale`; showtime is `ACTIVE` and within the counter grace window (`<= 20 minutes` after start, `BR-10`).
- **Main Flow:**
  1. Staff selects theater, date, and showtime.
  2. Staff selects available seats on the POS map, optionally enters walk-in customer name/phone, chooses `CASH` (with quick-cash change calculator), `CARD_POS`, or `TRANSFER`, and submits.
  3. System verifies no online customer holds a Redis lock on those seats (`BR-10`), books seats, issues tickets, records a `PAID` payment for exact revenue parity, and broadcasts seat updates to online viewers.
- **Outcome:** Tickets are confirmed immediately and a thermal K80 ticket slip is ready to print.
- **Exceptions & Rejection Reasons:**

| Condition | Outcome |
| --- | --- |
| Showtime is `CANCELED` or > 20m past start (`BR-10`) | Rejected ("Showtime unavailable for counter sale") |
| Any selected seat is `BOOKED` or actively held online (`BR-10`) | Rejected (`409 Conflict`, "Seat is currently held or booked") |
| Cash given is less than total | Client warning blocks submission until sufficient cash is entered |

## `UC-10`: Gate Check-In

- **Actor:** Gate Staff (`STAFF` / `MANAGER` / `ADMIN`).
- **Preconditions:** Authenticated staff on `/admin/check-in`.
- **Main Flow:**
  1. Staff scans the customer's QR/barcode via camera (or types the reservation code into the autofocused input).
  2. System validates reservation status (`CONFIRMED`), showtime status (`ACTIVE`), check-in window (`30m before` to `20m after` start, `BR-10`), and prior check-in flag.
  3. System records check-in timestamp and plays confirmation feedback inline while keeping input focused for the next guest.
- **Outcome:** Guest is admitted and duplicate reuse of the same ticket at the gate is blocked.
- **Exceptions:**
  - Reservation not found -> warning banner `"Ticket not found — check code"`.
  - Already checked in -> warning banner showing the original check-in time.
  - Outside `-30m .. +20m` window or unpaid/canceled -> rejected with clear reason.
  - Browser lacks `BarcodeDetector` API -> camera button degrades gracefully to manual input.

## `UC-15`: Counter Combo Sale & Pickup Queue (`BL-01`)

- **Actor:** Concession / Box-Office Staff (`STAFF`).
- **Preconditions:** Active combos configured in catalog.
- **Main Flow:**
  1. Staff sells a standalone combo order on the POS **Combos** tab (`CASH`/`CARD_POS`/`TRANSFER`).
  2. Order enters the pending pickup queue (`CONFIRMED`), or appears directly on the **Pickup** tab.
  3. When handing over popcorn/drinks, staff clicks **Mark Collected**, transitioning the order to `COLLECTED` atomically.
- **Outcome:** Concession revenue is tracked and pickup fulfillment is auditable without double-dispensing.
- **Exceptions:** Marking an already `COLLECTED` order is rejected cleanly.

## `UC-16`: Paper Ticket Pickup (`collect`), Fast Lookup & Daily Summary (`BL-02`)

- **Actor:** Box-Office Staff (`STAFF`).
- **Preconditions:** Customer presents a `CONFIRMED` reservation code or single-ticket code at the counter.
- **Main Flow:**
  1. Staff looks up the order by reservation or single-ticket code on the POS **Pickup** tab.
  2. Staff clicks **Confirm Ticket Pickup** (`collect`), recording `collectedAt` and `collectedBy` separately from gate check-in.
  3. Staff views the **Daily Summary** tab to reconcile total cash, card, transfer, and online collections for the shift.
- **Outcome:** Paper ticket handover is tracked independently of auditorium entry and end-of-shift cash reconciliation is instant.
- **Exceptions:** Unpaid/canceled orders cannot be marked collected; missing codes return clear not-found feedback.
