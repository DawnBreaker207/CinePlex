# CinePlex — Cinema Ticketing & Box Office Platform

Hệ thống đặt vé và vận hành rạp chiếu phim **Single-Brand Non-SaaS**, xây dựng theo kiến trúc **10-module Modular Monolith** (Spring Boot 3.5 / Java 21) kết hợp **Angular 20 Zoneless** (Signals + SignalStore).

---

## 1. Kiến trúc & Công nghệ cốt lõi

| Lớp | Công nghệ & Quy chuẩn |
| --- | --- |
| **Backend** | Java 21 (Virtual Threads, AppCDS), Spring Boot 3.5, Spring Modulith / ArchUnit (`*ModuleApi` ↔ `internal`), Flyway (`V1`–`V18`), `JdbcClient` + JPA |
| **Frontend** | Angular 20 (Zoneless, `OnPush`, SignalStore), Tailwind CSS + Ng-Zorro, `ngx-translate` (`vi` / `en` parity 100%) |
| **Data & Messaging** | MySQL `8.4.5` (InnoDB, `daily_revenue_rollup`, partition-ready `audit_log`), Redis `7` (Lua atomic seat hold + Two-Tier Cache Pub/Sub + distributed lock), RabbitMQ (Transactional Outbox Claim-then-Publish) |
| **Thanh toán & Realtime** | VietQR / VNPAY / MoMo (server-side quote + HMAC/signature check), SSE seat-map broadcast (`ShowtimeSseTokenStore`) |
| **Bảo mật & Tuân thủ** | JWT + Refresh Token rotation + revocation, RBAC `AuthorizationExpressions`, Cryptographic SHA-256 Audit Ledger, Nghị định 13/2023/NĐ-CP PII scrubbing |

---

## 2. Quickstart (Chạy Local)

### Hạ tầng (MySQL, Redis, RabbitMQ)
```powershell
Set-Location D:\Code\CinePlex\infra
Copy-Item .example.env .env   # cấu hình biến môi trường trước khi chạy
docker compose up -d
```

### Backend (Spring Boot)
```powershell
Set-Location D:\Code\CinePlex\backend
.\mvnw.cmd test
.\mvnw.cmd spring-boot:run -pl dawn-web "-Dspring-boot.run.profiles=dev,local"
```

### Frontend (Angular 20)
```powershell
Set-Location D:\Code\CinePlex\frontend
npm.cmd install
npm.cmd run lint
npm.cmd test -- --watch=false --browsers=ChromeHeadless
npx.cmd ng serve --port 4200
```

---

## 3. Bản đồ Tài liệu (`docs/`)

| Tài liệu | Mục đích |
| --- | --- |
| [docs/INDEX.md](./docs/INDEX.md) | Mục lục trung tâm toàn bộ tài liệu dự án |
| [docs/ONBOARDING.md](./docs/ONBOARDING.md) | Hướng dẫn 15 phút cho developer mới & quickstart |
| [docs/architecture/overview.md](./docs/architecture/overview.md) | Kiến trúc Modular Monolith & luồng đặt vé 3 pha |
| [docs/architecture/database-schema.md](./docs/architecture/database-schema.md) | Lược đồ MySQL, quan hệ bảng & canonical enums |
| [docs/operations/setup.md](./docs/operations/setup.md) | Hướng dẫn cài đặt, biến môi trường, Docker & scripts vận hành |
| [docs/testing/testing-strategy.md](./docs/testing/testing-strategy.md) | Ma trận kiểm thử (Unit, Testcontainers IT, k6, Chaos, Playwright) |
| [docs/security/INVARIANTS.md](./docs/security/INVARIANTS.md) | Các bất biến bảo mật & SRE (`I1`–`I4`) bắt buộc tuân thủ |
