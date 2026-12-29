# CinePlex — Quy tắc cho AI Agent & Developer

Đọc `docs/architecture/overview.md` trước để nắm bức tranh tổng thể, rồi áp dụng đúng các luật bắt buộc bên dưới.

## Stack thật đang dùng

| Layer | Tech |
| --- | --- |
| Backend | Spring Boot 3.5.3 · Java 21 · 10 Maven Modules (`dawn-*`) · MySQL + Flyway |
| Cache & Async | Redis (soft-hold ghế, lockout, velocity) · RabbitMQ + Outbox (`ProcessedEvent`) |
| AI | LangChain4j (`dawn-ai`) |
| Frontend | Angular 20 (Zoneless) · NgRx Signals (`signalStore` + `withCallState`, đã gỡ hoàn toàn NgRx Classic Store) · `ng-zorro-antd` · Tailwind v4 · `@ngx-translate` |
| Observability | Prometheus + Grafana + Tempo (Tracing) + Loki + Promtail |

## Luật theo loại việc — đọc trước khi làm

| Loại việc | Đọc |
| --- | --- |
| Mọi task có sửa code hoặc docs | `docs/rules/workflow.md` |
| Viết, sửa hoặc xóa tài liệu trong `docs/` | `docs/rules/docs.md` & `docs/INDEX.md` |
| Code trong `backend/` | `docs/rules/backend.md` |
| Code trong `frontend/` | `docs/rules/frontend.md` |
| Viết, sửa hoặc chạy test (unit, ArchUnit, E2E) | `docs/rules/testing.md` |
| Bảo mật, phân quyền, thanh toán, SRE | `docs/security/INVARIANTS.md` |
| Triển khai nâng cấp, sửa conflict hoặc bàn giao giữa các Agent | `docs/architecture/master-plan.md` |

## Tuyệt đối không làm — Backend & Infra

| # | Không được | Lý do |
| --- | --- | --- |
| 1 | Import `internal/` hoặc `service.impl/` của module khác | Chỉ giao tiếp qua `*ModuleApi` hoặc `dawn-common` — enforce bởi `ModularArchitectureTest` |
| 2 | Gắn `@Transactional` hoặc inject `Repository`/`*ServiceImpl` trong Controller | Controller chỉ điều phối HTTP DTO → Service interface |
| 3 | Dùng `@Autowired` field injection | Dùng constructor injection (`@RequiredArgsConstructor`) |
| 4 | Đặt `@Scheduled` ngoài các class `*Job` / `*Scheduler` / `*Publisher` | Giữ ranh giới tác vụ nền rõ ràng |
| 5 | Bật `hibernate.ddl-auto` khác `none` hoặc tắt `flyway.validate-on-migrate` | Mọi thay đổi schema phải qua Flyway migration `V*__*.sql` |
| 6 | Bỏ demo seed SQL vào `db/migration/` mặc định | Seed demo đặt ở `db/seed/` và chỉ nạp qua profile `local` |
| 7 | Gọi payment gateway / AI / HTTP ngoài bên trong DB `@Transactional` | Giữ transaction ngắn, tránh giữ lock & connection pool |
| 8 | Bắn SSE / RabbitMQ / xóa cache trước khi DB commit | Dùng `AfterCommit.run(...)` |

## Tuyệt đối không làm — Frontend & AI (`dawn-ai`)

| # | Không được | Lý do |
| --- | --- | --- |
| 1 | Dùng role `MODERATOR` hoặc hardcode chỉ `ROLE_ADMIN` | Đồng bộ 5 role `USER \| STAFF \| MANAGER \| ADMIN \| OWNER` với `roleGuard` |
| 2 | Commit TMDB JWT token hoặc secrets vào `environment*.ts` | Gọi TMDB qua Backend Proxy `/api/v1/movie/tmdb/**` |
| 3 | Để `console.log`/`error` thừa trong service hoặc dùng `via.placeholder.com` | Giữ console sạch, fallback qua `/assets/images/placeholder-poster.svg` |
| 4 | Thêm tool mutate (hủy vé, hoàn tiền, duyệt review) vào AI Chat | `dawn-ai` là **Read-Only** tuyệt đối; bọc untrusted text trong `<untrusted_data>` |
