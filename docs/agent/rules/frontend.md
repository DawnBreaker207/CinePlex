# Frontend Rules (`frontend/`)

> Mandatory Angular 20 Zoneless, SignalStore, realtime, and code-hygiene standards for the frontend workspace.

## 1. Stack & Standards
- Angular 20 with `provideZonelessChangeDetection()`, standalone components, and modern control flow (`@if`, `@for`, `@switch` — **never** use `*ngIf` / `*ngFor`).
- UI kit: `ng-zorro-antd` + Tailwind CSS v4.
- Internationalization: use `@ngx-translate/core` (`public/i18n/`), never hardcode new display copy when i18n is enabled.
- Runtime config: resolve API URLs via `loadRuntimeConfig()` (`core/config/runtime-config.ts`, reading `/assets/config.json` in container deployments).

## 2. State Management
- **100% `@ngrx/signals` (`signalStore`)**: `AuthStore`, `MovieStore`, `TheaterStore`, `ShowtimeStore`, `HomeStore`, `SeatStore`, and `ReservationStore` all use `signalStore` and reuse `withCallState()` (`core/stores/call-state.feature.ts`).
- **Never** reinstall or write NgRx Classic Store (`@ngrx/store`, `@ngrx/effects`, `@ngrx/store-devtools`).

## 3. Realtime, Time, HTTP & RxJS
- Never compute seat-hold countdowns with raw `new Date()` when `ServerClockService` (`core/services/time/server-clock.service.ts`) is available.
- SSE connections must go through `SseService` (`core/services/sse/sse.service.ts`), using `ZombieSocketWatchdog` (45s) to auto-reconnect when backend heartbeats (`SseHeartbeatJob` 20s) drop.
- Background requests (polling/heartbeat/silent refresh) must use `HTTP_CONTEXT.silent()` (`core/constants/http-context.tokens.ts`) to suppress unwanted error toasts or spinners.
- Every `.subscribe(...)` inside a component/directive must use `takeUntilDestroyed(...)` or `DestroyRef` to prevent memory leaks.
- Never use `any` (wrap missing Web API typings in a local interface) and never leave stray `console.log` statements.
- For Angular route redirects that preserve query params (e.g. `?tab=checkin`, `?tab=ai`), use a `RedirectFunction` (`() => inject(Router).parseUrl('/admin/...')`) instead of a string `redirectTo`, which strips query parameters.
- Keep `nz-sider` free of `nzBreakpoint` and `(nzCollapsedChange)` bindings so `localStorage`-persisted sidebar state is never overwritten on load or resize.
- Admin navigation uses the 13-item tabbed-hub sidebar (`ADMIN_NAV_GROUPS` + `COMMAND_PALETTE_EXTRA_ITEMS`), and all admin templates must pass ESLint `design/no-admin-slop` and `design/no-admin-min-h-dvh`.
- **Component & Type Hygiene**: Keep non-trivial components in separate `.component.ts` + `.component.html` files (target <= 350–400 LOC `.ts`), use signal APIs (`input()`, `output()`, `computed()`), define strict Union Types for status/severity fields in `domain/<module>/*.model.ts`, guard `withComponentInputBinding` route inputs with `transform`, and never use `eslint-disable*`, `@ts-ignore`, `@ts-expect-error`, or `@ts-nocheck`.

## 4. Verification Commands
- `npm.cmd run lint` (0 errors)
- `npm.cmd run build`
- `npx.cmd ng test --watch=false --browsers=ChromeHeadless`
