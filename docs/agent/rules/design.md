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
