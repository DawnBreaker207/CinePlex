# CinePlex — Mục lục Tài liệu (`docs/INDEX.md`)

> Điểm vào tra cứu toàn bộ **100%** tài liệu dự án CinePlex. Mọi file trong `docs/` tuân thủ [Luật viết và giữ tài liệu](./rules/docs.md).

## 1. Luật làm việc (`docs/AGENTS.md`, `docs/rules/`)

| Tài liệu | Đối tượng | Nội dung chính |
| --- | --- | --- |
| [AGENTS.md](./AGENTS.md) | AI & Developer | Stack thực tế, bảng luật bắt buộc & những điều tuyệt đối cấm |
| [ONBOARDING.md](./ONBOARDING.md) | Developer mới | Lộ trình 15 phút chạy local & lệnh verify nhanh |
| [workflow.md](./rules/workflow.md) | AI & Developer | Quy trình 5 bước, cấu trúc repo, lệnh kiểm tra nhanh |
| [backend.md](./rules/backend.md) | Backend | Modular Monolith, `*ModuleApi`, Flyway, Outbox, `AfterCommit`, `Clock` |
| [frontend.md](./rules/frontend.md) | Frontend | Angular 20 Zoneless, SignalStore + `withCallState()`, SSE resilience |
| [design.md](./rules/design.md) | Frontend, Design | Quy tắc thiết kế Modern Cinema Crimson (palette, typography, anti box-soup) |
| [testing.md](./rules/testing.md) | QA & Developer | Unit tests, ArchUnit (`ModularArchitectureTest`), OpenAPI snapshot, E2E |
| [performance-verification.md](./rules/performance-verification.md) | Backend, SRE | Quy chuẩn đo kiểm hiệu năng & chống regression |
| [docs.md](./rules/docs.md) | Chủ dự án, AI | 5 luật giữ tài liệu không cũ, mã truy vết `UC-xx` / `BR-xx` / `I1`–`I4` |

## 2. Nghiệp vụ & Thiết kế (`docs/business/`, `docs/design/`)

| Tài liệu | Đối tượng | Nội dung chính |
| --- | --- | --- |
| [user-story.md](./business/user-story.md) | Chủ dự án, AI | Mục tiêu, chức năng `UC-01`..`UC-14`, quy tắc `BR-01`..`BR-12`, backlog `BL-01`..`BL-14` |
| [ui-spec.md](./design/ui-spec.md) | Frontend, Design | Đặc tả giao diện, hệ thống thiết kế và luồng màn hình |
| [design-system.md](./design/design-system.md) | Frontend, Design | Tokens, Light/Dark Canvas, typography & layout chuẩn (gộp từ `frontend/DESIGN.md`) |
| [product-principles.md](./design/product-principles.md) | Product, Design | Đối tượng người dùng, brand personality & nguyên tắc UX (gộp từ `frontend/PRODUCT.md`) |

## 3. Kiến trúc, Dữ liệu & ADR (`docs/architecture/`)

| Tài liệu | Đối tượng | Nội dung chính |
| --- | --- | --- |
| [overview.md](./architecture/overview.md) | AI, Developer | Kiến trúc Modular Monolith (10 module `dawn-*`), luồng đặt vé 3 pha, SSE, hạ tầng |
| [master-plan.md](./architecture/master-plan.md) | AI, Tech Lead | Lộ trình 8 pha (Non-SaaS), danh sách conflict P0/P1, hạng mục nâng cấp & Gate kiểm chứng |
| [state-machine.md](./architecture/state-machine.md) | AI, Backend | State machine của Reservation, Seat và Payment |
| [database-schema.md](./architecture/database-schema.md) | Backend, DBA | Lược đồ cơ sở dữ liệu MySQL, quan hệ bảng & canonical enums |
| [adr-001-db-scale-redesign-100m.md](./architecture/adr/adr-001-db-scale-redesign-100m.md) | Backend, DBA | ADR chuẩn hóa schema 10M–100M (`V18`), chống phình bảng & Expand-and-Contract |
| [adr-002-long-term-storage-and-archival.md](./architecture/adr/adr-002-long-term-storage-and-archival.md) | Backend, SRE | ADR lưu trữ 4 tầng Hot/Warm/Cold/Backup-PITR (5–10 năm) & tuân thủ Nghị định 13 |

## 4. API & Kiểm thử (`docs/api/`, `docs/postman/`, `docs/testing/`)

| Tài liệu | Đối tượng | Nội dung chính |
| --- | --- | --- |
| [endpoints.md](./api/endpoints.md) | Frontend, Backend, QA | Danh sách REST API `/api/v1/*`, phân quyền, idempotency |
| [Collection.json](./postman/Collection.json) | QA, Developer | Postman Collection đồng bộ với API hiện tại |
| [Environment.json](./postman/Environment.json) | QA, Developer | Postman Environment mẫu |
| [testing-strategy.md](./testing/testing-strategy.md) | QA, Backend, SRE | Chiến lược kiểm thử ISO/IEC/IEEE 29119 (Unit, Testcontainers IT, k6, Chaos, Playwright) |

## 5. Vận hành & Cài đặt (`docs/operations/`)

| Tài liệu | Đối tượng | Nội dung chính |
| --- | --- | --- |
| [setup.md](./operations/setup.md) | DevOps, Developer | Biến môi trường, Docker Compose, Flyway `db/seed/`, monitoring & scripts |
| [dev-accounts.md](./operations/dev-accounts.md) | Developer, QA | Tài khoản demo seed (`V100`) & URL truy cập nhanh local |
| [migration-cutover-runbook.md](./operations/migration-cutover-runbook.md) | Backend, DBA, SRE | Quy trình Expand-and-Contract Flyway zero-downtime & rollback |
| [production-readiness.md](./operations/production-readiness.md) | SRE, Tech Lead | Checklist sẵn sàng lên Production |
| [backup-restore-runbook.md](./operations/backup-restore-runbook.md) | SRE, DBA | Quy trình sao lưu & khôi phục dữ liệu |
| [incident-response-playbook.md](./operations/incident-response-playbook.md) | SRE, On-call | Playbook xử lý sự cố vận hành |
| [scale-10m-100m-benchmark-and-partitioning.md](./operations/scale-10m-100m-benchmark-and-partitioning.md) | Backend, DBA | Benchmark MySQL 3M+ dòng, keyset cursor, rollup & chiến lược partitioning |

## 6. Bảo mật & SRE (`docs/security/`)

| Tài liệu | Đối tượng | Nội dung chính |
| --- | --- | --- |
| [INVARIANTS.md](./security/INVARIANTS.md) | Security, SRE, AI | 4 nhóm bất biến bảo mật & SRE (`I1`–`I4`) không được vi phạm |
| [rbac-pii-matrix.md](./security/rbac-pii-matrix.md) | Security, Backend | Ma trận phân quyền RBAC & xử lý dữ liệu cá nhân (PII) |
| [audit-checklist.md](./security/audit-checklist.md) | Security, Tech Lead | Checklist rà bảo mật & tuân thủ trước khi release |

## 7. Lưu trữ lịch sử (`docs/archive/`)

| Tài liệu | Đối tượng | Nội dung chính |
| --- | --- | --- |
| [campaign-and-dynamic-pricing-plan.md](./archive/campaign-and-dynamic-pricing-plan.md) | AI, Tech Lead | Kế hoạch Campaign & Dynamic Pricing đã hoàn tất Batches A–D + đối chiếu tham khảo |
| [technical-debt-audit.md](./archive/technical-debt-audit.md) | Tech Lead, Developer | Snapshot audit technical debt chỉ-đọc ngày 2026-12-28 |
