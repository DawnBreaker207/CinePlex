# Hướng dẫn Cài đặt & Vận hành (`setup.md`)

Tài liệu hướng dẫn thiết lập môi trường phát triển cục bộ và triển khai hệ thống CinePlex bằng Docker.

## 1. Yêu cầu hệ thống

- **Java**: JDK 21 (cho backend Maven).
- **Node.js**: v20+ (cho frontend Angular 20).
- **Docker**: Version 24.0.0+ và **Docker Compose** 2.20.0+ (tối thiểu 4GB RAM).

## 2. Chạy nhanh với Docker

### Bước 1: Clone repository

```bash
git clone https://github.com/DawnBreaker207/CinePlex
cd CinePlex
```

### Bước 2: Cấu hình biến môi trường (`.env`)

Tạo file `.env` từ mẫu:

```bash
cp .example.env .env
```

> [!IMPORTANT]
> Khi chạy bên trong Docker network, `SPRING_DATASOURCE_URL` phải dùng tên service `mysql` thay vì `localhost` (ví dụ: `jdbc:mysql://mysql:3306/booking_ticket`).

| Nhóm | Biến môi trường | Giá trị mẫu / Mô tả |
| --- | --- | --- |
| Infrastructure | `MYSQL_PORT` / `REDIS_PORT` / `SPRING_PORT` | `3307` / `6379` / `8888` |
| Database | `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | `jdbc:mysql://mysql:3306/booking_ticket` |
| Crypto Master Key | `APP_CRYPTO_MASTER_KEY` | 32-byte base64 key cho `SecretEnvelope` (bắt buộc ở `prod`) |
| VietQR | `VIETQR_BANK_BIN`, `VIETQR_ACCOUNT_NO`, `VIETQR_WEBHOOK_SECRET` | Webhook HMAC-SHA256 tương thích SePay/Casso/PayOS |
| Storage | `APP_STORAGE_PROVIDER` (`local`/`s3`), `S3_ENDPOINT`, `S3_BUCKET`, `S3_ACCESS_KEY`, `S3_SECRET_KEY` | S3/SeaweedFS hoặc Local |
| Frontend Runtime | `APP_API_URL` | URL API inject vào `/assets/config.js` qua `frontend/docker/entrypoint.sh` |
| TMDB | `TMDB_API_KEY` | TMDB API Read Access Token, chỉ dùng bởi backend proxy |
| VNPay | `VNPAY_TMN_CODE`, `VNPAY_SECRET_KEY`, `VNPAY_RETURN_URL` | Sandbox VNPay (`http://localhost:4200/paymentResult`) |
| Mailtrap | `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` | `sandbox.smtp.mailtrap.io` |
| Auth (JWT) | `JWT_SECRET`, `JWT_EXPIRATION`, `JWT_REFRESH_EXPIRATION` | Secret key & TTL (access ≤ 15m, refresh ≤ 7d) |
| Cloudinary | `CLOUD_NAME`, `API_KEY`, `API_SECRET`, `FOLDER_NAME` | Thư mục lưu media trên Cloudinary |

### Bước 3: Khởi chạy Stack chính & Monitoring

```bash
# Stack chính (App, MySQL, Redis, RabbitMQ, Nginx)
docker compose -f infra/docker-compose.yml up --build -d

# Stack giám sát (Prometheus + alerts.yml, Grafana, Tempo, Loki, Promtail)
docker compose -f infra/docker-compose.monitor.yml up -d
```

Dừng và xóa toàn bộ volume:

```bash
docker compose -f infra/docker-compose.yml down -v
```

## 3. Chạy Local Development (không dùng Docker cho App)

1. **Flyway Seed**: Dữ liệu demo (`V7`–`V9`) nằm trong `backend/dawn-web/src/main/resources/db/seed/` và **chỉ** được nạp khi chạy với profile `local` (`-Dspring.profiles.active=local`). Production/staging không bao giờ nạp seed demo (bất biến `I1`).
2. **Backend**:
   ```powershell
   cd D:\Code\CinePlex\backend
   .\mvnw.cmd test
   ```
3. **Frontend**:
   ```powershell
   cd D:\Code\CinePlex\frontend
   npm.cmd run lint
   npm.cmd run build
   npm.cmd test -- --watch=false --browsers=ChromeHeadless
   ```

## 4. Scripts Kiểm tra & Vận hành

| Script | Mục đích |
| --- | --- |
| `backend/scripts/check-openapi-contract.ps1` | Kiểm tra snapshot OpenAPI contract (`OpenApiContractSnapshotTest`) tránh breaking change |
| `infra/scripts/smoke-test.ps1` | Smoke test health check, auth & API cơ bản sau deploy |
| `infra/scripts/run_chaos_redis_test.ps1` | Kiểm thử fail-closed (`503`) khi Redis gián đoạn |
| `infra/scripts/load-test-seathold.js` | k6 load test flash-sale 20 VU tranh chấp giữ cùng 1 ghế (`seatHold`) |

## 5. Endpoints truy cập mặc định

| Thành phần | URL |
| --- | --- |
| Frontend App | `http://localhost:4200` |
| Backend API | `http://localhost:8888` |
| Swagger UI | `http://localhost:8888/swagger-ui.html` |
| OpenAPI JSON | `http://localhost:8888/api-docs` |
| JWKS RS256 | `http://localhost:8888/.well-known/jwks.json` |

> **Tài khoản seed (profile `local`)**: `user1` / `user1234` (`ROLE_USER`). Mật khẩu admin cấu hình qua `ADMIN_PASSWORD` trong `.env`.
