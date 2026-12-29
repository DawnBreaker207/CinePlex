# Design System & UI Rules (`docs/agent/rules/design.md`)

> Visual design rules for CinePlex (Modern Cinema Crimson) covering color canvas, typography, geometry, and accessibility.

- **Color Palette**:
  - **Brand Accent**: Cinema Crimson `--color-primary: #e11d48` (`hover: #be123c`, Dark hover `#f43f5e`, `--color-on-primary: #ffffff`). Use red sparingly for brand mark, primary CTA, active tabs, and selected seats.
  - **Light Canvas (default)**: Soft off-white `--color-bg: #f4f4f7`, `--color-surface-card: #fcfcfd`, `--color-surface-elevated: #efeff3`, `--color-border: rgba(17,17,21,0.09)` so dark photography never clashes against stark `#ffffff`.
  - **Dark Canvas (optional)**: Matte OLED `--color-bg: #0a0a0c`, `--color-surface-card: #121216`, `--color-surface-elevated: #1a1a20`, `--color-border: rgba(255,255,255,0.08)`.
- **Typography**: Enforce single-family **`Be Vietnam Pro`** (400–800) globally across `body`, native controls (`button`, `input`, `textarea`, `select`), and all Ng-Zorro `.ant-*` components, with `tabular-nums` for prices, times, counts, and dates. Reserve **`JetBrains Mono`** strictly for reservation codes, vouchers, QR/VietQR references, and TOTP recovery codes.
- **Unified Geometry & Anti Box-Soup Layout**:
  - **Buttons & chips**: Pill CTAs (`rounded-full`). **Media/panels**: `rounded-2xl`. **Inputs**: `rounded-xl`.
  - **Auth / Hero / Detail**: Full-bleed edge-to-edge cinema backdrops melting seamlessly into `--color-bg` via directional scrims (never hard vertical 50/50 cuts or floating bordered cards).
  - **Header/Date-strip**: One open Page-Header (`h1` + description + thin bottom hairline) and one inline Date-strip (`29/12`) across Discovery pages.
  - **Frameless `2:3` movie posters** with subtle elevation and hover-reveal quick booking pill (no clunky full-width bordered buttons under every poster).
  - **Open canvas across Info, Account & Booking**: Separate content with negative space, subtle tonal fills, and thin hairlines instead of nested `1px` borders.
- **Motion & Accessibility**: Smooth `180–260ms` `cubic-bezier(0.22, 1, 0.36, 1)` transitions; `aria-hidden="true"` on decorative icons; `aria-label` on icon-only controls; `aria-pressed` on toggle chips/seats.

## Admin Console Guardrails (`[data-theme="admin"]`)

- **Geometry & Tokens**: Admin uses **Stripe / Linear / Vercel** geometry & contrast (Light `#f6f7f9`/`#fff`/`#e5e7eb`, Dark `#09090b`/`#111114`/`#232328`, `--radius-btn: 6px`, `--radius-input: 6px`, `--radius-card: 8px`, subtle `0 1px 2px` card shadow, `.admin-surface`, zero gradients/glows). Enforce readable desktop scale (`14px` body/table, `36px` controls, `12px 16px` table padding, `32×32px` `.admin-action-btn`).
- **Restrained Crimson**: Reserve `#e11d48` strictly for the single primary CTA per view, active nav left bar / tab underline, and brand mark. Pagination active and filter Apply buttons use neutral ink. Codes, IDs, actors, actions, types, and row actions must use neutral ink. Use dot-indicator `nz-tag` strictly on Status columns.
- **Shell & Page Anatomy**: Single `60px` topbar (`h-[60px]`), flat-grouped sidebar (`256px`/`68px`, `h-9` rows) with full-width icon-only collapse toggle in the sidebar bottom footer, real breadcrumbs from `admin.routes.ts`, **no bottom footer**, and fluid `.admin-page` wrapper (no narrow `max-w-7xl` caps on tables). **Never** use `min-h-dvh` or `min-h-screen` inside `features/admin/**/*.html` and never nest `<nz-header>` inside feature pages.
- **Three Surface Archetypes**:
  - *Management / CRUD*: Single-row header (`h1` + true dataset count + max 1 primary CTA), wrapping filter chips (`flex-wrap`), horizontal-scroll table with `.admin-action-btn` (`28x28px`), checkbox bulk actions where applicable.
  - *Operations / Telemetry (Dashboard)*: Label data live only with update timestamp and stale state; Line/Area charts for trends and bullet/progress bars for targets, with accessible numeric fallback.
  - *Box-Office Focus Mode* (`/admin/pos`, `/admin/checkin`): Auto-collapses sidebar on entry and keeps primary counter controls `>= 40px` tall.
- **KPIs, States & Forms**: Only show `.admin-kpi-strip` / `.admin-inline-stats` for true full-dataset metrics (no per-page `pageTotal` chips). Use `app-async-view` for loading/error/empty states with inline retry (never `blur-[4px]` overlay; `<app-loading>` uses flat `2px` top progress bar + `opacity-50`). Validate forms `onBlur` with `aria-describedby` inline errors and a focusable `role="alert"` error summary on multi-error submit.
- **Icons, Settings & Overlays**: Use tree-shaken **Lucide** (`strokeWidth="1.75"`) for Admin UI icons (`nz-icon` only for Ng-Zorro internals). Consolidate Display Settings (`density`, `theme`, `sidebar`, `language`) inside `<app-auth-menu [adminMode]="true" />`. Anchor admin toasts at `bottomRight`. Use **sub-routes** (`/new`, `/:id`) for heavy editors (`movie`, `article`), **Right Drawer (`520–640px`)** with shared sticky header/footer shell (`nzMaskClosable: false`, dirty guard, auto-focus, `Ctrl+Enter`) for medium forms/details, **small Modal (`<= 480px`)** for quick 1–3 field actions/confirmations, and `nz-popconfirm` for single-row deletes.
