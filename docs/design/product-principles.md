# CinePlex Product Principles (`docs/design/product-principles.md`)

> Product users, brand personality, and core UX principles guiding all CinePlex interfaces.

## Users

Two distinct user groups:

- **Cinema staff & admins** — Box-office managers, theater operators, and administrators who use the dashboard daily for movie scheduling, showtime management, seat/room configuration, voucher campaigns, article publishing, user management, and revenue reporting. They work under operational pressure (showtime conflicts, sold-out screenings, customer queries at the counter).
- **End customers** — General public browsing the cinema website to view now-showing movies, select seats, apply vouchers, pay online via VNPay/MoMo/VietQR, and manage booking history. They expect a fast, intuitive, mobile-friendly booking flow completable in under 2 minutes.

## Product Purpose

CinePlex is a full-stack cinema ticket booking and management platform. It replaces fragmented box-office workflows and paper-based scheduling with a unified operations dashboard while giving customers a modern self-service booking experience — from browsing showtimes to digital ticket delivery.

Success is measured by: admin teams completing scheduling and reporting in one dashboard (no spreadsheets), and customers completing a booking without leaving the site.

## Brand Personality

**Modern Cinema Crimson · Confident · Warm**

- **Modern Cinema:** Soft light default (`#f4f4f7`) for daylight readability and operational clarity, paired with a first-class matte OLED dark theme (`#0a0a0c`) for cinema immersion.
- **Confident:** Trustworthy admin panels with clear data, reliable actions, and safe transaction handling. Cinema Crimson (`#e11d48`) signals primary actions, not alarm.
- **Warm:** Subtle crimson warmth without cluttering or obstructing user tasks.

## Anti-References

Avoid the **Generic SaaS Dashboard** trap: overdone admin templates with heavy sidebars, metric overload on every page, zero personality, and a cookie-cutter enterprise feel. Every screen should feel purpose-built for either a cinema operator or a movie-goer.

## Design Principles

1. **Tool that disappears** — Follow Ant Design conventions predictably so users feel immediately at home across every screen.
2. **Restrained color commitment** — Cinema Crimson (`#e11d48`) is the single brand accent for primary CTAs, active selections, and state indicators only; neutrals carry the surface.
3. **Vietnamese-first, globally-ready** — Full `@ngx-translate` i18n (`vi.json` and `en.json` with 100% key parity); every static string uses the translate pipe.
4. **Density with clarity** — Admin tables carry rich operational data without visual noise; client booking flows are spacious and focused on one task per step.
5. **Mobile-conscious admin** — Internal tools work on phones and tablets with responsive tables, touch-friendly targets (`>= 44px`), and breakpoint-adapted layouts.

## Accessibility & Inclusion

Follow standard web accessibility practices: semantic HTML, alt text on all images, keyboard-navigable forms, explicit `aria-label` on icon-only controls, `prefers-reduced-motion` support, and `>= 4.5:1` color contrast for body text.
