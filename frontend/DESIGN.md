---
name: "CinePlex"
description: "Cinema ticket booking and management platform"
colors:
  primary: "#e4002b"
  primary-dark: "#b4001f"
  primary-light: "#feecf0"
  gold: "#d9a441"
  surface: "#1a1a1a"
  surface-card: "#ffffff"
  surface-elevated: "#f1efeb"
  card-hover: "#efece8"
  muted: "#64748b"
  border: "#e2dfd9"
  bg: "#f7f6f4"
  success: "#2d7d46"
  warning: "#d97706"
  info: "#2563eb"
  danger: "#dc2626"
  text-secondary: "#52525b"
  text-faint: "#71717a"
  focus: "#0284c7"
  dark-primary: "#ff3b52"
  dark-primary-dark: "#ff6b7a"
  dark-primary-light: "#2d1515"
  dark-gold: "#e0ac52"
  dark-muted: "#94a3b8"
  dark-border: "#2d3748"
  dark-bg: "#0b0d10"
  dark-surface: "#edf2f7"
  dark-surface-card: "#161a20"
  dark-surface-elevated: "#1e242d"
  dark-text-secondary: "#cbd5e1"
  dark-card-hover: "#1b2028"
  dark-text-faint: "#64748b"
  dark-focus: "#5ec8ff"
  dark-success: "#48bb78"
  dark-warning: "#ecc94b"
  dark-info: "#63b3ed"
  dark-danger: "#fc8181"
typography:
  display:
    fontFamily: "Manrope, sans-serif"
    fontWeight: 700
  body:
    fontFamily: "Manrope, sans-serif"
    fontSize: "0.875rem"
    fontWeight: 400
    lineHeight: 1.5
  mono:
    fontFamily: "JetBrains Mono, monospace"
    fontWeight: "400-700"
rounded:
  card: "12px"
  btn: "8px"
  input: "8px"
spacing:
  page: "2rem"
  section: "2rem"
  card-inner: "1.5rem"
components:
  button-primary:
    backgroundColor: "{colors.primary}"
    textColor: "#ffffff"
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
    rounded: "{rounded.btn}"
    width: "36px"
    height: "36px"
---

# Design System: CinePlex

## Overview

**Creative North Star: "Editorial Cinema — Light-First"**

CinePlex uses **Light Mode as the default primary standard** across both Client and Admin: a warm paper canvas (`#f7f6f4`), crisp flat white cards (`#ffffff`) with subtle 1px borders (`#e2dfd9`), and restrained **Marquee Red** (`#e4002b` light / `#ff3b52` dark) reserved for actions, selections, and key states.

**Dark Mode** (`#0b0d10` canvas, `#161a20` cards) is a first-class secondary theme toggled via the `.dark` class on `<html>` (persisted in `localStorage` under `cineplex.theme`, bootstrapped pre-paint in `index.html` to eliminate flash-of-wrong-theme). Only photographic backdrops (hero slider and movie detail banner) keep dark scrims in Light Mode; modals, `ticket-stub`, booking summary body, dropdowns, and chat follow the active theme.

**Core Principles:**
- **Single Source of Truth** — all semantic colors, radii, and fonts live in `src/styles.css` (`@theme` + `.dark`). Never mix `neutral-*`, `slate-*`, and `gray-*` ramps for the same semantic role.
- **Restrained Brand Accent** — Marquee Red occupies ≤10% of any screen. Gold (`#d9a441` / `#e0ac52`) marks VIP/premium signals only, never action buttons.
- **Flat-at-Rest** — static cards, tables, and panels use `1px solid var(--color-border)`. Shadows appear only on overlays (modals, popovers, dropdowns, floating pills) or interactive hover.
- **UI Primitives First** — shared primitives in `src/app/shared/ui/` wrap `ng-zorro-antd` behaviors and native elements behind one API, replacing ad-hoc `::ng-deep` and `!bg-primary` overrides.
- **Dual Tree-Shaken Icon Policy** — use **Lucide (`lucide-angular`)** for custom UI and cinema-domain icons (`Ticket`, `Armchair`, `Theater`, `Popcorn`, `Clapperboard`, `Languages`, etc.), and **`nz-icon`** strictly for `ng-zorro-antd` widgets/internals. **NEVER** import the full `icons` object from `lucide-angular` or `Object.values(nzList)` from `@ant-design/icons-angular/icons`; register only icons actually used in `src/app/lucide-icons.ts` and `src/app/icons-provider.ts`. Inline SVGs are reserved for third-party payment marks and seat icons.

## Colors

### Brand & Accent
- **Marquee Red** (`--color-primary`: `#e4002b` light / `#ff3b52` dark): Primary buttons, selected states, countdown emphasis, active tabs/links.
- **Marquee Deep** (`--color-primary-dark`: `#b4001f` light / `#ff6b7a` dark): Hover/active states.
- **Marquee Light** (`--color-primary-light`: `#feecf0` light / `#2d1515` dark): Soft tint for active menu items, selected rows, focus chips.
- **Gold** (`--color-gold`: `#d9a441` light / `#e0ac52` dark): VIP seats, premium tags, special offers only.

### Neutrals (Semantic Only)
- **Canvas** (`--color-bg`: `#f7f6f4` / `#0b0d10` dark)
- **Card Surface** (`--color-surface-card`: `#ffffff` / `#161a20` dark)
- **Elevated Surface** (`--color-surface-elevated`: `#f1efeb` / `#1e242d` dark)
- **Hover Wash** (`--color-card-hover`: `#efece8` / `#1b2028` dark)
- **Border** (`--color-border`: `#e2dfd9` / `#2d3748` dark)
- **Ink** (`--color-surface`: `#1a1a1a` / `#edf2f7` dark)
- **Text Secondary** (`--color-text-secondary`: `#52525b` / `#cbd5e1` dark)
- **Muted** (`--color-muted`: `#64748b` / `#94a3b8` dark)
- **Text Faint** (`--color-text-faint`: `#71717a` / `#64748b` dark) — decorative microcopy only
- **Focus Ring** (`--color-focus`: `#0284c7` / `#5ec8ff` dark)

### Semantic Status
- **Success** (`--color-success`: `#2d7d46` / `#48bb78` dark)
- **Warning** (`--color-warning`: `#d97706` / `#ecc94b` dark)
- **Info** (`--color-info`: `#2563eb` / `#63b3ed` dark)
- **Danger** (`--color-danger`: `#dc2626` / `#fc8181` dark)

### Seat-Type & Status Mapping (Client & Admin)
- **Available Normal**: Neutral slate (`text-slate-500 dark:text-slate-400`)
- **Available VIP**: Gold (`text-gold`)
- **Available Couple**: Purple (`text-purple-500 dark:text-purple-400`) — double-width cell spanning two columns
- **Selected**: Marquee Red (`text-primary`)
- **Hold**: Warning outline (`text-warning`)
- **Booked**: Muted disabled gray (`text-neutral-300 dark:text-neutral-700`)

## Typography

- **Sans Family:** `Manrope` (`400;500;600;700;800`) — all UI prose and headings.
- **Mono Family:** `JetBrains Mono` (`400;500;600;700`) — seat codes, prices, countdowns, booking references (always paired with `tabular-nums`).

### Scale
- **Page Title (`h1`)**: `text-2xl sm:text-3xl font-bold tracking-tight` (no `font-black`).
- **Section Title (`h2`)**: `text-lg sm:text-xl font-bold`.
- **Card Title (`h3`)**: `text-base font-semibold`.
- **Body**: `text-sm font-normal leading-relaxed` (`14px`).
- **Caption / Label**: `text-xs font-medium` (`12px`). **Minimum font size is `12px`** (except compact numeric badges).

## Layout & Shapes

- **Container**: `max-w-7xl mx-auto px-4 sm:px-6 lg:px-8` across Client pages.
- **Shells**:
  - `MainLayout` (public client, header + footer).
  - `AuthLayout` (minimal brand + back-to-home + theme toggle, no full header/footer).
  - `ErrorLayout` (centered error state).
- **Radii**: Cards & panels `12px` (`rounded-xl`); buttons, inputs & seat cells `8px` (`rounded-lg`); pills/avatars `rounded-full`.
- **Elevation**: Flat `1px border-[var(--color-border)]` at rest; shadows reserved for modals, dropdowns, floating toolbars, and hover feedback.
- **Seat Map**: Fixed 15-column frame, 36px square cells (`h-9 w-9`), `justify-center-safe` inside `overflow-x-auto` so scrolling never clips sticky row letters.

## Currency, Localization & Guardrails

- **Currency**: Always use `currencyFormat` pipe (never raw `| currency: "VND"`).
- **i18n**: All visible UI strings go through `| translate` (`vi.json` / `en.json`). Never reuse `admin.*` keys on Client pages.
- **ESLint Rules (`eslint.config.js`)**:
  - `design/no-sub-xs-text` — flags `text-[0..11px]` in `src/app/features/**/*.html`.
  - `design/no-raw-form-elements` — forbids raw `<select>` and bare `<textarea>` (without `nz-input`) in `src/app/features/**/*.html`.
- **Accessibility & Motion**:
  - Always provide `aria-label` on icon-only buttons and respect `prefers-reduced-motion: reduce`.
  - No `transition: all` on new code — transition explicit properties (`color`, `background-color`, `border-color`, `transform`, `opacity`).
  - Maintain `>= 44px` tap targets on primary mobile controls and zero horizontal overflow at `375px` and `1280px`.
  - Theme follows stored user choice (`.dark` class on `<html>` + `cineplex.theme`), bootstrapped pre-paint via inline script in `index.html`.
