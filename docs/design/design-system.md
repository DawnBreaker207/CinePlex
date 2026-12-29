# CinePlex Design System (`docs/design/design-system.md`)

> Single source of truth for product principles, design tokens, Light/Dark Canvas themes, typography, geometry, and layout guardrails; synced with [design.md](../agent/rules/design.md) and [styles.css](../../frontend/src/styles.css).

## Product Principles & Brand Personality

### Users & Purpose
- **Cinema staff & admins** — Box-office managers, theater operators, and administrators handling movie scheduling, showtimes, rooms, pricing, vouchers, articles, users, and revenue reporting under operational pressure.
- **End customers** — Movie-goers browsing now-showing films, selecting seats, applying vouchers, paying via VNPay/MoMo/VietQR, and managing bookings in under 2 minutes.

### Brand Personality: Modern Cinema Crimson · Confident · Warm
- **Modern Cinema:** Soft light default (`#f4f4f7`) for daylight operational clarity, paired with a first-class matte OLED dark theme (`#0a0a0c`) for cinema immersion.
- **Confident & Warm:** Cinema Crimson (`#e11d48`) signals primary CTAs and active states cleanly without generic SaaS box-soup or metric overload.

### Core UX Principles
1. **Tool that disappears** — Follow Ant Design conventions predictably across every screen.
2. **Restrained color commitment** — Cinema Crimson (`#e11d48`) is the single brand accent; neutrals carry the surface.
3. **Vietnamese-first, globally-ready** — Full `@ngx-translate` i18n (`vi.json` and `en.json` with 100% key parity); every static string uses the translate pipe.
4. **Density with clarity & mobile-conscious admin** — Rich operational tables without noise; responsive layouts with `>= 44px` touch targets, `aria-label` on icon-only controls, `prefers-reduced-motion`, and `>= 4.5:1` contrast.

## Design Tokens

```yaml
name: "CinePlex"
description: "Cinema ticket booking and management platform"
colors:
  primary: "#e11d48"
  primary-dark: "#be123c"
  primary-light: "#fff1f2"
  on-primary: "#ffffff"
  gold: "#d97706"
  surface: "#111115"
  surface-card: "#fcfcfd"
  surface-elevated: "#efeff3"
  card-hover: "#e8e8ee"
  muted: "#64646f"
  border: "rgba(17, 17, 21, 0.09)"
  bg: "#f4f4f7"
  bg-admin: "#f4f4f7"
  success: "#16a34a"
  warning: "#d97706"
  info: "#2563eb"
  danger: "#dc2626"
  text-secondary: "#4f4f59"
  text-faint: "#737380"
  focus: "#e11d48"
  dark-primary: "#e11d48"
  dark-primary-dark: "#be123c"
  dark-primary-light: "rgba(225, 29, 72, 0.14)"
  dark-gold: "#f59e0b"
  dark-muted: "#9898a6"
  dark-border: "rgba(255, 255, 255, 0.08)"
  dark-bg: "#0a0a0c"
  dark-bg-admin: "#0a0a0c"
  dark-surface: "#f4f4f6"
  dark-surface-card: "#121216"
  dark-surface-elevated: "#1a1a20"
  dark-text-secondary: "#c9c9d4"
  dark-card-hover: "#1e1e26"
  dark-text-faint: "#848494"
  dark-focus: "#fb7185"
  dark-success: "#4ade80"
  dark-warning: "#fbbf24"
  dark-info: "#60a5fa"
  dark-danger: "#f87171"
typography:
  display:
    fontFamily: "Be Vietnam Pro, system-ui, -apple-system, sans-serif"
    fontWeight: 700
  body:
    fontFamily: "Be Vietnam Pro, system-ui, -apple-system, sans-serif"
    fontSize: "0.875rem"
    fontWeight: 400
    lineHeight: 1.5
  mono:
    fontFamily: "JetBrains Mono, ui-monospace, monospace"
    fontWeight: "400-700"
rounded:
  card: "16px"
  btn: "9999px"
  input: "12px"
spacing:
  page: "2rem"
  section: "2rem"
  card-inner: "1.5rem"
components:
  button-primary:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.on-primary}"
    rounded: "{rounded.btn}"
    padding: "8px 20px"
  button-ghost:
    backgroundColor: "transparent"
    textColor: "{colors.text-secondary}"
    rounded: "{rounded.btn}"
    padding: "8px 16px"
  input:
    backgroundColor: "{colors.surface-card}"
    textColor: "{colors.surface}"
    rounded: "{rounded.input}"
    padding: "8px 12px"
  card:
    backgroundColor: "{colors.surface-card}"
    rounded: "{rounded.card}"
    padding: "{spacing.card-inner}"
  seat-cell:
    backgroundColor: "{colors.surface-card}"
    textColor: "{colors.surface}"
    rounded: "8px"
    width: "36px"
    height: "36px"
```

## Overview

**Creative North Star: "Modern Cinema Crimson — Soft Light Default & Matte OLED Dark"**

CinePlex uses **Light Mode as the default primary standard** across Client and Admin: a soft off-white canvas (`#f4f4f7`), crisp cards (`#fcfcfd`) with subtle translucent hairlines (`rgba(17, 17, 21, 0.09)`), and restrained **Cinema Crimson** (`#e11d48`, hover `#be123c`) reserved for brand mark, primary CTAs, active tabs, and selected seats.

**Dark Mode** (Matte OLED `#0a0a0c` canvas, `#121216` cards, `#1a1a20` elevated surfaces, `rgba(255, 255, 255, 0.08)` borders) is a first-class theme toggled via the `.dark` class on `<html>` (persisted in `localStorage` under `cineplex.theme`, bootstrapped pre-paint in `index.html`).

**Core Principles:**
- **Single Source of Truth** — all semantic colors, radii, and fonts live in `src/styles.css` (`@theme` + `.dark`). Never mix hardcoded `bg-white`, `neutral-*`, `slate-*`, or `gray-*` ramps where a semantic token applies.
- **Restrained Brand Accent** — Cinema Crimson (`#e11d48`) is used sparingly for brand mark, primary CTA, active tabs, and selected seats; secondary/repeated row actions (such as retry buttons in dense queues) prefer outlined or neutral styles. Gold (`#d97706` / `#f59e0b`) marks VIP/premium signals only.
- **Unified Geometry & Anti Box-Soup** — pill CTAs (`rounded-full` / `--radius-btn: 9999px`), media/cards/panels (`rounded-2xl` / `--radius-card: 16px`, `.bento-card` on Admin Dashboard), inputs (`rounded-xl` / `--radius-input: 12px`). Separate sections with negative space, subtle tonal fills, and thin hairlines instead of nested `1px` borders.
- **UI Primitives First** — shared primitives in `src/app/shared/ui/` wrap `ng-zorro-antd` behaviors behind one API.
- **Dual Tree-Shaken Icon Policy** — use **Lucide (`lucide-angular`)** for custom UI and cinema-domain icons, and **`nz-icon`** strictly for `ng-zorro-antd` widgets/internals. Register only icons actually used in `src/app/lucide-icons.ts` and `src/app/icons-provider.ts`.

## Colors

### Brand & Accent
- **Cinema Crimson** (`--color-primary`: `#e11d48`): Primary buttons, selected states, countdown emphasis, active tabs/links.
- **Crimson Deep** (`--color-primary-dark`: `#be123c`): Hover/active states (Dark focus `#fb7185`).
- **Crimson Light** (`--color-primary-light`: `#fff1f2` light / `rgba(225, 29, 72, 0.14)` dark): Soft tint for active menu items, selected rows, focus chips.
- **Gold** (`--color-gold`: `#d97706` light / `#f59e0b` dark): VIP seats, premium tags, forecast series, special offers only.

### Neutrals (Semantic Only)
- **Canvas** (`--color-bg` / `--color-bg-admin`: `#f4f4f7` light / `#0a0a0c` dark)
- **Card Surface** (`--color-surface-card`: `#fcfcfd` light / `#121216` dark)
- **Elevated Surface** (`--color-surface-elevated`: `#efeff3` light / `#1a1a20` dark)
- **Hover Wash** (`--color-card-hover`: `#e8e8ee` light / `#1e1e26` dark)
- **Border** (`--color-border`: `rgba(17, 17, 21, 0.09)` light / `rgba(255, 255, 255, 0.08)` dark)
- **Ink** (`--color-surface`: `#111115` light / `#f4f4f6` dark)
- **Text Secondary** (`--color-text-secondary`: `#4f4f59` light / `#c9c9d4` dark)
- **Muted** (`--color-muted`: `#64646f` light / `#9898a6` dark) — meets >= 4.5:1 body contrast in Light and Dark modes
- **Text Faint** (`--color-text-faint`: `#737380` light / `#848494` dark) — decorative microcopy only
- **Focus Ring** (`--color-focus`: `#e11d48` light / `#fb7185` dark)

### Semantic Status
- **Success** (`--color-success`: `#16a34a` light / `#4ade80` dark)
- **Warning** (`--color-warning`: `#d97706` light / `#fbbf24` dark)
- **Info** (`--color-info`: `#2563eb` light / `#60a5fa` dark)
- **Danger** (`--color-danger`: `#dc2626` light / `#f87171` dark)

### Seat-Type & Status Mapping (Client & Admin)
- **Available Normal**: Neutral muted (`text-slate-500 dark:text-slate-400`)
- **Available VIP**: Gold (`text-gold`)
- **Available Couple**: Purple (`text-purple-500 dark:text-purple-400`) — double-width cell spanning two columns
- **Selected**: Cinema Crimson (`text-primary`)
- **Hold**: Warning outline (`text-warning`)
- **Booked**: Muted disabled gray (`text-neutral-300 dark:text-neutral-700`)

## Typography

- **Sans Family:** **`Be Vietnam Pro`** (`400–800`) — enforced globally across `body`, native controls (`button`, `input`, `textarea`, `select`), and all Ng-Zorro `.ant-*` components. Pair with **`tabular-nums`** for KPI values, prices, times, counts, percentages, and dates.
- **Mono Family:** **`JetBrains Mono`** (`400–700`, `.font-mono`) — reserved **strictly** for reservation codes, vouchers, QR/VietQR references, and TOTP recovery codes.

### Scale
- **Page Title (`h1`)**: `text-2xl sm:text-3xl font-bold` (no `font-black`).
- **Section Title (`h2`)**: `text-lg sm:text-xl font-bold`.
- **Card Title (`h3`)**: `text-base font-semibold`.
- **Body**: `text-sm font-normal leading-relaxed` (`14px`).
- **Caption / Label**: `text-xs font-medium` (`12px`). **Minimum font size is `12px`** (except compact numeric badges).

## Layout & Shapes

- **Container**: `max-w-7xl mx-auto px-4 sm:px-6 lg:px-8` across Client pages.
- **Full-Bleed Media**: Auth, Hero, and Detail pages use edge-to-edge backdrops melting seamlessly into `--color-bg` via directional scrims. Frameless `2:3` movie posters reveal booking actions on hover.
- **Discovery Headers**: One open Page-Header (`h1` + description + thin bottom hairline) and one inline Date-strip (`29/12`).
- **Shells**:
  - `MainLayout` (public client, header + footer).
  - `AdminLayout` (`h-dvh`, fixed sidebar + top navbar + `#main-content` scroll container).
  - `AuthLayout` (minimal brand + back-to-home + theme toggle).
  - `ErrorLayout` (centered error state).
- **Radii**: Cards & panels `16px` (`rounded-2xl`, `.bento-card` on Admin); pill buttons & chips `9999px` (`rounded-full`); inputs `12px` (`rounded-xl`).
- **Elevation**: Subtle `1px border-[var(--color-border)]` at rest; shadows reserved for overlays (modals, dropdowns, floating toolbars) and `.bento-card`.
- **Seat Map**: Fixed 15-column frame, 36px square cells (`h-9 w-9`), `justify-center-safe` inside `overflow-x-auto`.

## Currency, Localization & Guardrails

- **Currency**: Always use `currencyFormat` pipe (never raw `| currency: "VND"`).
- **i18n**: All visible UI strings go through `| translate` (`vi.json` / `en.json`). Never reuse `admin.*` keys on Client pages.
- **ESLint Rules (`eslint.config.js`)**:
  - `design/no-sub-xs-text` — flags `text-[0..11px]` in `src/app/features/**/*.html`.
  - `design/no-raw-form-elements` — forbids raw `<select>` and bare `<textarea>` (without `nz-input`) in `src/app/features/**/*.html`.
- **Accessibility & Motion**:
  - Smooth `180–260ms` `cubic-bezier(0.22, 1, 0.36, 1)` transitions; explicit properties only (no `transition: all`); respect `prefers-reduced-motion: reduce`.
  - `aria-hidden="true"` on decorative icons; `aria-label` on icon-only buttons; `aria-pressed` on toggle chips/seats.
  - Maintain `>= 44px` tap targets on primary mobile controls and zero horizontal overflow at `375px`, `1024px`, and `1440px`.
  - Maintain `>= 4.5:1` contrast for normal text in both Light and Dark themes.

## Admin Console Design Language (`[data-theme="admin"]`)

> Linear / Stripe-inspired operational console: flat surfaces, crisp `1px` hairlines, compact scannable geometry, and strict separation from Client B2C pill styling.

### 1. Visual Style & Admin-Scoped Tokens
- **Style**: **Stripe / Linear / Vercel Dashboard** — crisp surface contrast (Light `#f6f7f9` canvas / `#ffffff` card / `#e5e7eb` hairline; Dark `#09090b` canvas / `#111114` card / `#232328` hairline), subtle `0 1px 2px rgba(16,24,40,0.04)` elevation on cards, zero gradients/glows, zero pastel icon boxes.
- **Readable Scale (Flexible for Desktop & 24"+ monitors)**:
  - Fluid `width: 100%` `.admin-page` with responsive padding (`20–36px`) — never choke tables with narrow `max-w-7xl` caps.
  - Default body/table font **`14px`**, table headers **`12px`** uppercase without vertical pipes (`th::before`), controls/inputs/buttons **`36px`**, table cells **`12px 16px`** (`compact`: `8px 12px`, `comfortable`: `14px 18px`), sidebar **`256px`/`68px`** with **`36px`** nav rows, action buttons **`32×32px`**.
- **Geometry**:
  - Controls, buttons, inputs, and status tags: `6px` (`--radius-btn: 6px`, `--radius-input: 6px`). Never use `rounded-full` on admin buttons, filter tabs, or table tags.
  - Panels, cards, and table containers: `8px` (`--radius-card: 8px`, `.admin-surface`).
- **Restrained Cinema Crimson (`#e11d48`)**:
  - **Only** use Crimson for the single primary CTA per view, active nav left bar / tab underline, and brand mark. Pagination active uses neutral inverted ink (`--color-surface`). Filter apply buttons (`Áp dụng`) use neutral `default`.
  - Reservation codes, IDs, actors, actions, types, and row actions **must** use neutral ink. Use dot-indicator `nz-tag` **only** on Status columns (zero rainbow tag soup).
- **No Footer & No Fake CRUD Stats**: Admin console omits the bottom copyright footer (`© 2026`). Do not render `.admin-inline-stats` strips above CRUD tables (show the true total beside `<h1>`; reserve stat bars for Dashboard and POS day summary).
- **Loading & Motion**: Never overlay tables with `blur-[4px]`; `<app-loading>` uses a flat top progress bar and subtle opacity fade (`opacity-50`).

### 2. App Shell & Navigation
- **Single 60px Topbar (`h-[60px]`)**: Aligned 1:1 with the `60px` sidebar logo bar. Never nest `<nz-header>` inside `<nz-header>` or add a second header bar inside feature pages (including Dashboard).
- **Breadcrumbs**: Every route in `admin.routes.ts` declares `data.breadcrumb` (i18n key) rendered in the topbar.
- **Flat-Grouped Sidebar (`256px` expanded / `68px` collapsed)**: Organize routes into flat sections (`Overview`, `Operations`, `Cinema`, `Commercial`, `System`) with `12px` (`text-xs`) section labels and `36px` (`h-9`) nav rows — no accordion collapsing.
- **Command Palette (`Ctrl+K` / `Cmd+K`)**: Role-filtered quick navigation across all admin pages defined in `admin-nav.config.ts`.
- **Mobile (`< md`)**: Left-sliding `nz-drawer` (`272px`) replacing horizontal nav strips.

### 3. Two Context Modes
- **Management Mode** (17 admin pages): High data clarity; table padding responds live to `data-density="compact|comfortable"`.
- **Box-Office Focus Mode** (`/admin/pos`, `/admin/checkin`): Auto-collapses the sidebar on entry and keeps primary counter controls `>= 40px` tall for rapid touch/mouse operation.

### 4. Page Anatomy & Data Tables
- **Page Wrapper**: Always wrap admin views in `.admin-page` — **never** use `min-h-dvh` or `min-h-screen` inside `nz-content` (prevents double scrollbars).
- **Header**: Use `app-page-header` or standard single-row header with `<h1>` (`20px font-semibold`), optional total count beside title, optional subtitle, and at most one primary CTA.
- **KPI Strip**: Only render `.admin-kpi-strip` (`repeat(auto-fit, minmax(190px, 1fr))`) for **true full-dataset metrics** (Dashboard, Refund, Combos, Campaigns, Voucher, Permissions). Never render fake per-page `pageTotal` or per-page counts alongside server-paginated tables.
- **Row Actions**: `.admin-action-btn` is `32×32px` (`border-radius: 6px`).
- **Async States & Forms**: Use `app-async-view` for loading/error/empty states with inline retry; use `bottomRight` Toast for mutation results, `onBlur` inline validation (`aria-describedby`), and a focusable `role="alert"` error summary for multi-error forms.
- **Operations Telemetry**: Label dashboard metrics live only when backed by an update timestamp and stale state; prefer Line/Area charts for trends (with solid/dashed differentiation and direct labels) and bullet/progress bars for targets, paired with accessible numeric data.

### 5. Overlay, Sub-Route & Destructive Action Policy
- **Dedicated Sub-Routes (`/new`, `/:id`)**: Complex forms and rich editors (`movie` including inline TMDB search, `article`) must use real URL routes instead of stacked modals so browser Back/F5 and link sharing work cleanly.
- **Right Drawer (`520–640px`)**: Medium forms and detail inspection preserving table context (`theater`, `showtime`, `reservation`, `voucher`, `campaigns`, `combos`, `pricing`, `audit`, `customers`). Use the shared Drawer Shell (`sticky header`, scrollable body, `sticky footer` with Cancel left / Primary Save right, auto-focus first input, `Ctrl+Enter` submit).
- **Small Modal (`max-w-[480px]`)**: Quick 1–3 field actions, POS receipt view, and high-risk confirmations only.
- **Dismiss Safety**: Set `nzMaskClosable: false` on all create/edit forms. `Esc` and `X` remain active and prompt an unsaved-changes confirmation when the form is dirty.
- **Destructive Actions**: Mandatory `nz-popconfirm` for soft/single-row deletes and Confirm Modal naming the target entity for irreversible/high-risk actions (user lock, refund approve/reject, batch job trigger).

### 6. Icon Policy & Runtime Display Settings
- **Icons**: Use **Lucide** (`strokeWidth="1.75"`, tree-shaken in `lucide-icons.ts`) for all Admin navigation, headers, KPIs, and row actions. Keep `nz-icon` strictly for `ng-zorro-antd` internal widget controls.
- **Display Settings**: Consolidated inside the Admin Profile menu (`<app-auth-menu [adminMode]="true" />`, backed by `AdminDisplaySettingsService`, `localStorage`-persisted) to avoid duplicating Theme/Language toggles on the Topbar. Controls Table Density (`compact | comfortable`), Theme (`light | dark | system`), Default Sidebar (`expanded | collapsed`), and Language (`vi | en`).
- **Sidebar Toggle & Notifications**: Full-width (`w-full h-10`) clickable icon-only collapse/expand button sits in the bottom footer of the left Sidebar (no text label). Notification bell uses `currentColor` directly (no `nz-badge` wrapper) with a crisp absolute badge count and no sticky `nz-tooltip`. Admin toast notifications anchor at `bottomRight` so they never cover header menus.
