# CinePlex — Onboarding 15 phút (`docs/ONBOARDING.md`)

> Hướng dẫn khởi động môi trường phát triển cục bộ cho lập trình viên mới. Nếu cần chi tiết biến môi trường hoặc Docker deploy, xem thêm [setup.md](./operations/setup.md).

## 1. Thứ tự đọc nhanh trước khi sửa code

1. [AGENTS.md](../AGENTS.md) & [docs/AGENTS.md](./AGENTS.md) — Stack thực tế & quy tắc bắt buộc.
2. [overview.md](./architecture/overview.md) — Kiến trúc 10-module Modular Monolith & luồng đặt vé 3 pha.
3. [INVARIANTS.md](./security/INVARIANTS.md) — 4 nhóm bất biến bảo mật & SRE (`I1`–`I4`).
4. [INDEX.md](./INDEX.md) — Mục lục toàn bộ tài liệu dự án.

## 2. Yêu cầu môi trường

- **Java 21** (khuyến nghị JDK 21+) & Maven Wrapper (`backend\mvnw.cmd`).
- **Node.js 20+** & npm (`npm.cmd` trên Windows PowerShell).
- **Docker Desktop** (chạy MySQL `8.4.5`, Redis `7`, RabbitMQ).

## 3. Khởi chạy trong 4 bước

### Bước 1 — Bật hạ tầng (MySQL, Redis, RabbitMQ)
```powershell
Set-Location D:\Code\CinePlex\infra
Copy-Item .example.env .env   # điền giá trị local trước khi chạy
docker compose up -d
```

### Bước 2 — Chạy Backend (`:8888`)
```powershell
Set-Location D:\Code\CinePlex\backend
.\mvnw.cmd install -DskipTests
Set-Location D:\Code\CinePlex\backend\dawn-web
java -jar target\dawn-web-0.0.1-SNAPSHOT.jar --spring.profiles.active=dev,local --server.port=8888
```
> Profile `dev,local` tự kích hoạt Flyway schema (`V1`–`V18`) và dữ liệu seed demo (`db/seed/V100`–`V101`).

### Bước 3 — Chạy Frontend (`:4200`)
```powershell
Set-Location D:\Code\CinePlex\frontend
npm.cmd install
npx.cmd ng serve --port 4200
```

### Bước 4 — Kiểm tra đăng nhập & tài khoản demo
Xem danh sách tài khoản seed và URL truy cập nhanh tại [dev-accounts.md](./operations/dev-accounts.md).

## 4. Lệnh kiểm chứng trước khi commit

| Phạm vi | Lệnh kiểm tra |
| --- | --- |
| **BE Unit & ArchUnit** | `Set-Location D:\Code\CinePlex\backend; .\mvnw.cmd test` |
| **BE Integration (Testcontainers)** | `Set-Location D:\Code\CinePlex\backend; .\mvnw.cmd test-compile failsafe:integration-test failsafe:verify -Pintegration -pl dawn-web` |
| **FE Lint + Build + Karma** | `Set-Location D:\Code\CinePlex\frontend; npm.cmd run lint; npm.cmd run build; npx.cmd ng test --watch=false --browsers=ChromeHeadless` |
