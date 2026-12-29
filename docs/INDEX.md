# CinePlex — Mục lục Tài liệu (`docs/INDEX.md`)

> Điểm vào tra cứu toàn bộ tài liệu dự án CinePlex. Mọi file trong `docs/` tuân thủ [Luật viết và giữ tài liệu](./rules/docs.md).

## 1. Luật làm việc & Bảo mật (Đọc trước khi sửa code)

| Tài liệu | Đối tượng | Nội dung chính |
| --- | --- | --- |
| [AGENTS.md](./AGENTS.md) | AI & Developer | Stack thực tế, bảng luật bắt buộc & những điều tuyệt đối cấm |
| [workflow.md](./rules/workflow.md) | AI & Developer | Quy trình 5 bước, cấu trúc repo, lệnh kiểm tra nhanh |
| [backend.md](./rules/backend.md) | Backend | Modular Monolith, `*ModuleApi`, Flyway, Outbox, `AfterCommit`, `Clock` |
| [frontend.md](./rules/frontend.md) | Frontend | Angular 20 Zoneless, SignalStore + `withCallState()`, SSE resilience |
| [testing.md](./rules/testing.md) | QA & Developer | Unit tests, ArchUnit (`ModularArchitectureTest`), OpenAPI snapshot, E2E |
| [docs.md](./rules/docs.md) | Chủ dự án, AI | 5 luật giữ tài liệu không cũ, mã truy vết `UC-xx` / `BR-xx` / `I1`–`I4` |
| [INVARIANTS.md](./security/INVARIANTS.md) | Security, SRE, AI | 4 nhóm bất biến bảo mật & SRE (`I1`–`I4`) không được vi phạm |

## 2. Nghiệp vụ & Thiết kế

| Tài liệu | Đối tượng | Nội dung chính |
| --- | --- | --- |
| [user-story.md](./business/user-story.md) | Chủ dự án, AI | Mục tiêu, danh sách chức năng `UC-01`..`UC-14`, quy tắc `BR-01`..`BR-12`, backlog `BL-01`..`BL-14` |
| [ui-spec.md](./design/ui-spec.md) | Frontend, Design | Đặc tả giao diện, hệ thống thiết kế và luồng màn hình |

## 3. Kiến trúc & Dữ liệu

| Tài liệu | Đối tượng | Nội dung chính |
| --- | --- | --- |
| [overview.md](./architecture/overview.md) | AI, Developer | Kiến trúc Modular Monolith (10 module `dawn-*`), luồng đặt vé 3 pha, SSE, hạ tầng |
| [master-plan.md](./architecture/master-plan.md) | AI, Tech Lead | Lộ trình 8 pha (Non-SaaS), danh sách conflict P0/P1, hạng mục nâng cấp & Gate kiểm chứng |
| [campaign-and-dynamic-pricing-plan.md](./architecture/campaign-and-dynamic-pricing-plan.md) | AI, Tech Lead | Kế hoạch Campaign & Dynamic Pricing + ma trận tính năng (`Go`, `DotNet-Cinema`) + bài học mở rộng (`Fraud-Detection`, `Realtime`, `Redis`, `Go-Devops`, `Auction`, `Warehouse`) |
| [technical-debt-audit.md](./architecture/technical-debt-audit.md) | Tech Lead, Developer | Snapshot audit technical debt read-only ngày 2026-12-28 |
| [state-machine.md](./architecture/state-machine.md) | AI, Backend | State machine của Reservation, Seat và Payment |
| [database-schema.md](./database-schema.md) | Backend, DBA | Lược đồ cơ sở dữ liệu MySQL & quan hệ bảng |

## 4. API & Kiểm thử tích hợp

| Tài liệu | Đối tượng | Nội dung chính |
| --- | --- | --- |
| [endpoints.md](./api/endpoints.md) | Frontend, Backend, QA | Danh sách REST API `/api/v1/*`, phân quyền, idempotency |
| [Collection.json](./postman/Collection.json) | QA, Developer | Postman Collection đồng bộ với API hiện tại |
| [Environment.json](./postman/Environment.json) | QA, Developer | Postman Environment mẫu |

## 5. Vận hành & Cài đặt

| Tài liệu | Đối tượng | Nội dung chính |
| --- | --- | --- |
| [setup.md](./deployment/setup.md) | DevOps, Developer | Biến môi trường, Docker Compose, Flyway `db/seed/`, monitoring & scripts kiểm tra |
