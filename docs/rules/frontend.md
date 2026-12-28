# Luật Frontend (`frontend/`)

## 1. Stack & Quy chuẩn
- Angular 20 với standalone components và control flow mới (`@if`, `@for`, `@switch` — **tuyệt đối không** dùng `*ngIf` / `*ngFor`).
- UI kit: `ng-zorro-antd` + Tailwind CSS v4.
- Đa ngôn ngữ: dùng `@ngx-translate/core` (`public/i18n/`), không hardcode text hiển thị mới nếu màn hình đang hỗ trợ i18n.

## 2. State Management
- **Đóng băng NgRx Classic Store** (`createAction` / `createReducer` / `createEffect`): không viết mới ở `core/auth`, `domain/movie`, `domain/showtime`, `domain/theater` ngoài việc bảo trì hoặc migrate sang `signalStore`.
- Tính năng mới ưu tiên `@ngrx/signals` (`signalStore`).

## 3. Realtime, Time & RxJS
- Không tự tính thời gian giữ ghế bằng `new Date()` thuần khi đã có `ServerClockService` (`core/services/time/server-clock.service.ts`).
- Mọi `.subscribe(...)` trong component/directive bắt buộc đi kèm `takeUntilDestroyed(...)` hoặc `DestroyRef` để tránh memory leak.
- Hạn chế `any` (chỉ dùng khi thật sự bất khả kháng với Web API chưa có typings) và không để sót `console.log` debug.

## 4. Lệnh kiểm tra
- `npm run lint`
- `npm run build`
- `npm test -- --watch=false`
