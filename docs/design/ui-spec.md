# UI Design Specification (`docs/design/ui-spec.md`)

> Self-contained UI wireframe and interaction specification for CinePlex Client and Admin flows (with sample copy mapped to `public/i18n/*.json`).

## 0. Tokens & Scale (Single Source of Truth)

**Color:** primary `#e11d48` / dark `#e11d48`; bg `#f4f4f7` / dark `#0a0a0c`; card `#fcfcfd` / dark `#121216`; card-hover (dark) `#1e1e26`; border `rgba(17,17,21,0.09)` / dark `rgba(255,255,255,0.08)`; secondary text `#4f4f59` / dark `#c9c9d4`; muted `#64646f` / dark `#9898a6`; gold `#d97706` / dark `#f59e0b`; focus `#e11d48` / dark `#fb7185`. Stray hex values are forbidden (see [design-system.md](./design-system.md)).

**Rule:** every theme is defined via CSS variables (`src/styles.css`); no stray hex values scattered across components. Poster mocks use a dark gradient matching the movie mood with a bottom scrim gradient so text remains legible.

**Typography:** `Be Vietnam Pro`; `JetBrains Mono` for codes and prices. H1 `2xl/3xl bold`, H2 `lg/xl bold`, body `sm`, caption `xs`.

**Spacing rhythm:** page `px-4 sm:px-6 lg:px-8`, sections spaced 32px apart, card `p-6 rounded-2xl border`, primary CTA `rounded-full`.

**Grid:** mobile 1–2 columns -> `sm` 2–3 -> `md` 3–4 -> `lg` 4–6. Content `max-w-7xl`.

**Elevation (z-index) layers:** content `0` -> sticky steps/tabs `30` -> header/navbar `40` -> modal `50` -> chat `50` -> toast `60`. Two sticky elements must never stack on top of each other.

## 1. Client Frame (Shell for Every User-Facing Page)

Frame: sticky header 64–80px -> content -> footer -> floating buttons.

```text
┌──────────────────────────────────────────────────────────────────┐
│ [■ CINEPLEX]  [📍 CinePlex District 1 ▾]  Home    Movies    [👤A]│
│  mobile: [☰ drawer] [■ CINEPLEX]                            [👤] │
├──────────────────────────────────────────────────────────────────┤
│  content: max-w-7xl, pt-6 pb-12                                  │
├──────────────────────────────────────────────────────────────────┤
│  ■ CINEPLEX         Quick Links       Support       Newsletter   │
│  The best cinema    Home              Contact       [Your email] │
│  experience...      Movies            FAQ           [Subscribe]  │
│  [f][yt][ig]        About Us          Terms                      │
│  © 2026 CinePlex. All rights reserved.                           │
└──────────────────────────────────────────────────────────────────┘
   [↑] [💬 chat 360x520]
```

## 2. Admin Frame (Shell for Every Admin Page)

Frame: sidebar 280px (collapsed 80px) + navbar 80px + scrolling content; on mobile the sidebar becomes a drawer.

```text
┌─ sidebar ────────────────┬─ navbar h-80 ────────────────────────┐
│ ■ CINEPLEX               │ Dashboard › Overview                 │
│ ANALYTICS                │ [🔍 Quick search...] [🔔5] [👤]       │
│  📊 Dashboard            ├─ content: py-10 px-4/sm:6/lg:8 ───────┤
│ CINEMA                   │ [H1 3xl + subtitle]   [+ Add New]    │
│  🎬 Movies 🏛 Theaters   │ [Filter card]                        │
│  🕒 Showtimes            │ [Table card + pagination]            │
│ OPERATIONS               │                                      │
│  🎟 Bookings ✅ Check-in │                                      │
│  🛒 Counter Sale (POS)   │                                      │
│ SYSTEM                   │                                      │
│  👥 Users 🎁 Vouchers    │                                      │
│  📰 Articles 📋 Audit    │                                      │
└──────────────────────────┴──────────────────────────────────────┘
```

## 3. Home `/home` — Homepage

Section 1: full-bleed slider 420/500px -> section 2: movie tab cards -> section 3: AI recommendation rail.

```text
┌─ Slider ────────────────────────────────────────────────────────┐
│ FEATURED MOVIE TITLE                                            │
│ Action • 138 min • ★ 8.2 (12.4k reviews)                        │
│ [ Book Ticket ]  [ Details ]                     ● ○ ○          │
└─────────────────────────────────────────────────────────────────┘
┌─ Card [ Now Showing | Coming Soon ] ────────────────────────────┐
│ ┌──────────┐ ┌──────────┐ ┌──────────┐ ┌──────────┐             │
│ │  poster  │ │  poster  │ │  poster  │ │  poster  │  2:3 ratio  │
│ │  Title 1 │ │  Title 2 │ │  Title 3 │ │  Title 4 │             │
│ │  Drama   │ │  Drama   │ │  Action  │ │  Action  │             │
│ │[ Book ]  │ │[ Book ]  │ │[ Book ]  │ │[ Book ]  │             │
│ └──────────┘ └──────────┘ └──────────┘ └──────────┘             │
│ loading: 6 skeletons • empty: illustration + "No movies found"  │
└─────────────────────────────────────────────────────────────────┘
┌─ Recommended for You (GET /ai/recommendations, hidden on err) ─┐
│ [Movie A] [Movie B] [Movie C] [Movie D] [Movie E] [Movie F]     │
└─────────────────────────────────────────────────────────────────┘
```

## 4. Movies `/movies` — Movie Listing

Controls merged into a single row (tabs + search + sort) -> responsive grid -> infinite scroll load-more, no numbered pagination.

```text
All Movies
[All (24)] [Now Showing (16)] [Coming Soon (8)]  [🔍 Search title, genre...] [Sort: Newest ▾]
┌────────┐ ┌────────┐ ┌────────┐ ┌────────┐ ┌────────┐ ┌────────┐
│ poster │ │ poster │ │ poster │ │ poster │ │ poster │ │ poster │
│ ★8.2   │ │ ★8.4   │ │ ★7.9   │ │ ★7.5   │ │ ★8.8   │ │ ★7.6   │
│ Title1 │ │ Title2 │ │ Title3 │ │ Title4 │ │ Title5 │ │ Title6 │
│[ Book ]│ │[ Book ]│ │[ Book ]│ │[ Book ]│ │[ Book ]│ │[ Book ]│
└────────┘ └────────┘ └────────┘ └────────┘ └────────┘ └────────┘
loading: 6 skeletons matching the card layout.
empty on search: "No movies matching '…'" + [Clear filters].
```

## 5. Detail `/movie/detail/:id` — Movie Detail

Hero spotlight section 480px -> horizontally scrolling showtime-chip section grouped by theater -> synopsis/reviews tabs.

```text
┌─ Hero spotlight (dark gradient scrim, 480px tall) ──────────────┐
│  ┌────────┐   MOVIE TITLE                                       │
│  │ poster │   ★ 8.2 · Drama · 131 min · C13                     │
│  │ 2:3    │   12.4k reviews                                     │
│  │ w-220  │   [ Book Now ]   [ ▶ Watch Trailer ]                │
│  └────────┘                                                     │
│  mobile: poster hidden, text overlays scrim with >= 4.5:1 ratio │
└─────────────────────────────────────────────────────────────────┘
Showtimes — Today
[● 29/12] [30/12] [31/12] [01/01] [02/01] -> (selected chip = crimson)
 CinePlex District 1 — Room 1
  ┌────────┐ ┌────────┐ ┌────────┐ ┌───────────────┐
  │ 09:00  │ │ 13:30  │ │ 17:00  │ │ 20:30         │
  │ 42 left│ │ 18 left│ │ 5 left │ │ Sold Out      │
  └────────┘ └────────┘ └────────┘ └───────────────┘
 CinePlex Thu Duc — Room 3
  [10:15 · 30 left] [15:45 · 12 left] [19:30 · 2 left ⚠]
  (⚠ = < 5 seats left, gold chip)
──────────────────────────────────────────────────────────────────
[ Synopsis ]   Reviews (3)
──────────────────────────────────────────────────────────────────
```

## 6. Reservation `/reservation` — Booking Flow

Frame `max-w-7xl`: sticky steps `z-30` -> 2 columns (sticky summary sidebar 380px) -> mobile: 1 column + sticky bottom bar. Seat status is conveyed with **distinct shapes** (color-blind safe), not color alone.

```text
[● 1 Select Seats ─── 2 Combos ─── 3 Review & Payment]
┌─ Seat Map ──────────────────┐ ┌─ Summary ──────────────────────┐
│      ╭ Screen ╮             │ │ [poster] MOVIE TITLE           │
│ A  □ □ □ □   □ □ □ □       │ │ District 1 · Room 1            │
│ B  □ □ □ □   □ □ □ □       │ │ Today · 19:30                  │
│ C  □ □ ▣ ▣   □ □ □ □       │ │ Selected seats [C5] [C6]       │
│ D  □ □ ▦ ▦   □ □ □ □       │ │ Subtotal   150,000 VND (mono)  │
│ E  ⬡ ⬡ ⬡ ⬡   ⬡ ⬡ ⬡ ⬡       │ │ ⏱ Hold expires in 14:42        │
│ G  ▤ ▤ ▤ ▤   ▤ ▤ ▤ ▤       │ │ (single timer on page)         │
│ □ Available ⬡ VIP ▣ Selected│ │ [Back]  [Hold Seats ->]        │
│ ▦ Held      ▤ Booked        │ │ Rule: max 8 seats per booking  │
└─────────────────────────────┘ └────────────────────────────────┘
Seat source: GET /seats/showtime/{id} + SSE stream.
When SSE reports a selected seat was locked by another user -> toast alert
and deduct from total immediately.
```

Step 2 — Combos (`ComboModule`):
- Optional combo cards with `[- 0 +]` quantity steppers, `[Skip]` button at equal visual weight with `[Continue ->]`, and separate line items in the summary sidebar.

Step 3 — Confirmation & Payment (`POST /reservation/{code}/voucher?code=`):
- Ticket recipient fields (`fullName`, `phone`, `email`) + voucher input (1-line inline error under input) + payment method radio cards (VNPay / MoMo / VietQR / Mock) + `[Pay Now · <finalAmount>]` CTA (disables on first click).

Result (`/paymentResult?status&reservationId`):
- Paper-ticket stub with barcode (`<= 160px`, text fallback on error), 10s auto-redirect with `[Cancel auto-redirect]`, `[Save ticket]`, `[Re-check payment]`, `[Back to Home]`. If webhook has not arrived yet, poll cleanly while showing `"Confirming payment..."`.

## 7. Profile `/profile`, Favorites & Auth

- **Profile `/profile`:** Tabs `[Profile | Bookings | My Vouchers | Privacy & Notifications]` (`email` read-only with lock icon; booking status filter chips with icon + text; 400px ticket-stub modal; voucher wallet + claim form; Decree 13 account anonymization + notification preferences).
- **Favorites `/favorites`:** 16:9 landscape cards with remove button; empty state with CTA `[Explore Movies]`.
- **Auth `/login`:** Centered `max-w-md` card with `[Sign In | Register]` tabs, email verification notice with 60s resend cooldown, and `/verify-email?token`.

## 8. Shared Components & Admin Table Conventions

- **Shared components:** `movie-card` (`2:3` poster, heart toggle, hover action), `seat` (`□ / ⬡ / ▣ / ▦ / ▤`), `ticket-stub`, `loading` (60% overlay), `error-state` (`⚠ title + 1-sentence reason + [Retry]`), `chat` (`360x520`), `auth-menu`.
- **Admin table conventions:** Filter card uses a distinct surface shade from the table; table uses crisp borders (`rounded-2xl`), right-aligned `tabular-nums` mono numbers, explicit `aria-label` on icon-only actions, and empty states with `[+ Add New]`.

## 9. Admin Pages Summary (Using Shell from Section 2)

- **Dashboard:** `[Week|Month|Quarter|Year]` + date range + `[Refresh] [Export PDF/Excel]` + 4 KPI cards (`totalRevenue` from `daily_revenue_rollup`, `ticketsSold`, `activeTheaters`, `seatUtilization`) + revenue chart (actual solid line + AI forecast dashed line) + Top 5 movies/theaters.
- **Movies:** Search/sort table + 900px 2-column modal (`[Autofill from TMDB]` directly under title; Cloudinary upload; Publish/Draft).
- **Theaters & Rooms + Seat Map:** Theater list -> Rooms sub-page (`2D/3D/IMAX`) -> interactive Seat Map editor (single-click type toggle, drag/row selection floating toolbar, save disabled until dirty).
- **Showtimes:** Filter by Theater + date range -> 900px modal (Theater -> cascading Room dropdown).
- **Reservations & Counter Sale (POS):** 4-column filter + read-only 480px detail modal; POS with 4 tabs (`Tickets`, `Combos`, `Pickup`, `Daily Summary`) and thermal K80 ticket slip.
- **Check-in:** Autofocused barcode/code input -> inline result banner (checked in / not found / already checked in).
- **Users, Vouchers, Articles & Audit Logs:** User role/active lock toggle with confirmation; Voucher 900px modal + maker-checker approval; Article 800px drawer; Audit Logs (`/admin/audit`) using `O(1)` keyset cursor pagination (`GET /api/v1/audit-logs/cursor`) with diff drawer.

## 10. Resolved UI Debt & Finalized UX Decisions

- Theme tokens unified in `src/styles.css` (Light default `#f4f4f7`, Dark OLED `#0a0a0c`, Cinema Crimson `#e11d48`).
- Single countdown timer on booking summary; `ServerClockService` used for hold TTL synchronization.
- Toast notifications stack top-right with 4s auto-dismiss for SSE seat conflicts and status updates.
- Seat holds require authentication (`AuthGuard`).
- Age-rating advisories (`C13`/`C16`/`C18`) displayed inline at checkout confirmation.
