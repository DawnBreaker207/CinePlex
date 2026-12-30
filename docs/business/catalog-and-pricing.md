# Catalog, Cinema & Dynamic Pricing (`docs/business/catalog-and-pricing.md`)

> Guest movie discovery and manager operations for movies, articles, theaters, seat maps, showtimes, vouchers, campaigns, and dynamic pricing.

## `UC-01`, `UC-02`, `UC-03`: Public Discovery (Guest)

- **Actor:** Guest or Customer.
- **Preconditions:** None (public endpoints).
- **Main Flow:**
  1. **`UC-01` Browse Movies:** Filter now-showing vs coming-soon movies and search by title/genre.
  2. **`UC-02` View Movie Details:** View synopsis, duration, genres, age rating (`P`/`C13`/`C16`/`C18`), trailer, and moderated reviews.
  3. **`UC-03` Browse Showtimes:** Select theater and date; system filters out `CANCELED` or past-cutoff showtimes (`BR-09`), dims sold-out ones, and auto-selects the nearest upcoming date if today has none left.
- **Outcome:** Guest discovers available screenings and enters the booking flow.
- **Exceptions:** Inactive/soft-deleted movies, theaters, or articles are hidden (`BR-11`).

## `UC-11`: Manage Movies & Articles

- **Actor:** Manager / Admin.
- **Preconditions:** Authenticated user with movie/content permissions.
- **Main Flow:**
  1. Manager creates or edits movies, optionally using **Autofill from TMDB** (proxied safely through backend).
  2. Manager uploads poster/backdrop images (validated via magic bytes, `BR-08`) and sets publish/draft status.
  3. Deleting a movie or article performs a soft delete (`isActive = false`, `BR-11`).
- **Outcome:** Catalog stays accurate without breaking historical ticket references.
- **Exceptions:** Invalid image signatures or duplicate article slugs are rejected (`400`/`409`).

## `UC-12`: Manage Theaters, Rooms & Advanced Seat Editor (`BL-07`)

- **Actor:** Manager / Admin.
- **Preconditions:** Authenticated admin/manager on `/admin/theater`.
- **Main Flow:**
  1. Create/edit theaters and rooms (`2D`, `3D`, `IMAX`), or initialize from a room layout template / clone an existing room.
  2. Edit seat types (`NORMAL`, `VIP`, `COUPLE`, `WHEELCHAIR`), or merge two adjacent single seats into a `COUPLE` seat (and split back).
- **Outcome:** Seat templates are saved and snapshotted onto future showtimes.
- **Exceptions:** Cross-room edits are blocked; soft-deleting a theater or room preserves existing bookings (`BR-11`).

## `UC-13`: Manage Showtimes & Maker-Checker Vouchers

- **Actor:** Manager / Admin / Owner.
- **Preconditions:** Active movie and room.
- **Main Flow:**
  1. **Showtimes:** Schedule showtime (`endTime = start + duration + 15m` cleaning buffer); system checks room overlap across midnight boundaries. Canceling an active showtime releases seats and flags paid orders for refund (`BR-03`).
  2. **Vouchers:** Creator submits voucher; high-discount vouchers (`> 50%` or `> 500,000 VND`) enter `PENDING_APPROVAL` and require a **different** authorized user (`OWNER` or `PRICING` permission) to approve (`BR-05`).
- **Outcome:** No overlapping room schedules and no single-person high-value voucher abuse.
- **Exceptions:** Deleting a showtime with `PENDING`/`CONFIRMED` bookings is rejected (`409`); self-approval of a voucher is rejected (`403`).

## `UC-17` & `UC-18`: Holiday Campaigns (`BL-03`) & Dynamic Pricing (`BL-04`)

- **Actor:** Manager / Admin.
- **Preconditions:** Valid date/time windows.
- **Main Flow:**
  1. **`UC-17` Holiday Campaigns:** Create a campaign (`startsAt < endsAt`, `perUserLimit`), attach promotional articles and vouchers, and enforce the shared campaign per-user limit (`BR-13`).
  2. **`UC-18` Dynamic Pricing:** Set base prices per seat type (`NORMAL`, `VIP`, `COUPLE`, `WHEELCHAIR`), define priority adjustment rules (day-of-week, time window, or specific holiday date), and verify via live quote preview (`BR-14`).
- **Outcome:** Promotional offers and dynamic pricing apply consistently without touching paid historical tickets.
- **Exceptions:** Invalid time windows (`startsAt >= endsAt`) are rejected (`400`).
