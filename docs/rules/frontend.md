# Luật Frontend (`frontend/`)

## 1. Stack & Quy chuẩn
- Angular 20 với `provideZonelessChangeDetection()`, standalone components và control flow mới (`@if`, `@for`, `@switch` — **tuyệt đối không** dùng `*ngIf` / `*ngFor`).
- UI kit: `ng-zorro-antd` + Tailwind CSS v4.
- Đa ngôn ngữ: dùng `@ngx-translate/core` (`public/i18n/`), không hardcode text hiển thị mới nếu màn hình đang hỗ trợ i18n.
- Runtime config: lấy URL API qua `loadRuntimeConfig()` (`core/config/runtime-config.ts`, đọc `/assets/config.js` khi chạy container).

## 2. State Management
- **100% dùng `@ngrx/signals` (`signalStore`)**: toàn bộ `AuthStore`, `MovieStore`, `TheaterStore`, `ShowtimeStore`, `HomeStore`, `SeatStore`, `ReservationStore` đều dùng `signalStore` và tái sử dụng `withCallState()` (`core/stores/call-state.feature.ts`).
- **Không cài lại** hoặc viết mới NgRx Classic Store (`@ngrx/store`, `@ngrx/effects`, `@ngrx/store-devtools`).

## 3. Realtime, Time, HTTP & RxJS
- Không tự tính thời gian giữ ghế bằng `new Date()` thuần khi đã có `ServerClockService` (`core/services/time/server-clock.service.ts`).
- Kết nối SSE đi qua `SseService` (`core/services/sse/sse.service.ts`), có `ZombieSocketWatchdog` (45s) tự reconnect khi mất heartbeat từ backend (`SseHeartbeatJob` 20s).
- Các request ngầm (polling/heartbeat/silent refresh) dùng `HTTP_CONTEXT.silent()` (`core/constants/http-context.tokens.ts`) để tránh bật toast lỗi hoặc spinner ngoài ý muốn.
- Mọi `.subscribe(...)` trong component/directive bắt buộc đi kèm `takeUntilDestroyed(...)` hoặc `DestroyRef` để tránh memory leak.
- Không dùng `any` (trừ trường hợp Web API chưa có typings thì phải bọc interface cục bộ) và không để sót `console.log` debug.

## 4. Lệnh kiểm tra
- `npm.cmd run lint` (0 errors)
- `npm.cmd run build`
- `npm.cmd test -- --watch=false --browsers=ChromeHeadless`
