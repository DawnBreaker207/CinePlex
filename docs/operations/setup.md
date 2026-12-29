# Setup & Operations Guide (`docs/operations/setup.md`)

> Local development setup, Docker Compose stack, environment variables, and verification scripts for CinePlex.

## 1. Prerequisites

- **Java**: JDK 21 (for Maven backend).
- **Node.js**: v20+ (for Angular 20 frontend).
- **Docker**: Version 24.0.0+ and **Docker Compose** 2.20.0+ (minimum 4 GB RAM).

## 2. Quickstart with Docker

### Step 1 — Clone Repository
```bash
git clone https://github.com/DawnBreaker207/CinePlex
cd CinePlex
```

### Step 2 — Configure Environment Variables (`.env`)
Copy the template from `infra/.example.env`:
```powershell
Copy-Item infra/.example.env infra/.env
```

> Inside the Docker network, `SPRING_DATASOURCE_URL` must reference the `mysql` service name instead of `localhost` (e.g., `jdbc:mysql://mysql:3306/booking_ticket`).

| Group | Variables | Sample Value / Description |
| --- | --- | --- |
| Infrastructure | `MYSQL_PORT` / `REDIS_PORT` / `SPRING_PORT` | `3307` / `6379` / `8888` |
| Database | `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | `jdbc:mysql://mysql:3306/booking_ticket` |
| Crypto Master Key | `APP_CRYPTO_MASTER_KEY` | 32-byte base64 key for `SecretEnvelope` (required in `prod`) |
| VietQR | `VIETQR_BANK_BIN`, `VIETQR_ACCOUNT_NO`, `VIETQR_WEBHOOK_SECRET` | HMAC-SHA256 webhook compatible with SePay/Casso/PayOS |
| Storage | `APP_STORAGE_PROVIDER` (`local`/`s3`), `S3_ENDPOINT`, `S3_BUCKET`, `S3_ACCESS_KEY`, `S3_SECRET_KEY` | S3/SeaweedFS or Local |
| Frontend Runtime | `API_URL` | API URL injected into `/assets/config.json` via `frontend/docker/entrypoint.sh` |
| TMDB | `TMDB_API_KEY` | TMDB API Read Access Token (backend proxy only) |
| VNPay | `VNPAY_TMN_CODE`, `VNPAY_SECRET_KEY`, `VNPAY_RETURN_URL` | VNPay Sandbox (`http://localhost:4200/paymentResult`) |
| Mailtrap | `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` | `sandbox.smtp.mailtrap.io` |
| Auth (JWT) | `JWT_SECRET`, `JWT_EXPIRATION`, `JWT_REFRESH_EXPIRATION` | Secret & TTL (access <= 15m, refresh <= 7d) |
| Cloudinary | `CLOUD_NAME`, `API_KEY`, `API_SECRET`, `FOLDER_NAME` | Media storage folder on Cloudinary |

### Step 3 — Start Core & Monitoring Stacks
```bash
# Core stack (App, MySQL, Redis, RabbitMQ, Nginx)
docker compose -f infra/docker-compose.yml up --build -d

# Monitoring stack (Prometheus + alerts.yml, Grafana, Tempo, Loki, Promtail)
docker compose -f infra/docker-compose.monitor.yml up -d
```

Tear down and remove volumes:
```bash
docker compose -f infra/docker-compose.yml down -v
```

## 3. Local Development (Without Dockerizing the App)

1. **Flyway Seeds**: Demo data (`V100`–`V101`) lives in `backend/dawn-web/src/main/resources/db/seed/` and loads **only** under the `local` profile (`--spring.profiles.active=dev,local`). Production/staging never loads demo seeds (invariant `I1`).
2. **Backend**:
   ```powershell
   Set-Location backend
   .\mvnw.cmd test
   ```
3. **Frontend**:
   ```powershell
   Set-Location frontend
   npm.cmd run lint
   npm.cmd run build
   npx.cmd ng test --watch=false --browsers=ChromeHeadless
   ```

## 4. Verification & Ops Scripts

| Script | Purpose |
| --- | --- |
| `backend/scripts/check-openapi-contract.sh` | Verifies OpenAPI contract snapshot (`OpenApiContractSnapshotTest`) against breaking changes |
| `infra/scripts/smoke-test.sh` | Post-deploy smoke test for health check, auth, and core endpoints |
| `infra/scripts/chaos-redis-drill.sh` | Verifies fail-closed (`503`) payment behavior and fail-open read paths when Redis stops |
| `infra/k6/seat-hold-race.js` | k6 flash-sale race test with 500–1000 VUs competing for 1 seat (`seatHold`) |

## 5. Default Local URLs

| Component | URL |
| --- | --- |
| Frontend App | `http://localhost:4200` |
| Backend API | `http://localhost:8888` |
| Swagger UI | `http://localhost:8888/api/v1/swagger-ui.html` |
| OpenAPI JSON | `http://localhost:8888/api/v1/api-docs` |
| JWKS RS256 | `http://localhost:8888/.well-known/jwks.json` |
| **Client Web (Booking)** | `http://localhost:4200` |
| **Admin Dashboard** | `http://localhost:4200/admin` |
| **POS Counter Sale** | `http://localhost:4200/admin/counter-sale` |
| **Audit Logs (Keyset Cursor)** | `http://localhost:4200/admin/audit` |

## 6. Seeded Demo Accounts (`dev,local` Only)

> Strictly for `dev,local` environments; never store staging or production credentials in documentation or Git.

### 6.1. Customer Accounts (`V100__seed_demo.sql`)

| Username | Email | Role | Local Password | Notes |
| --- | --- | --- | --- | --- |
| `user1` | `user1@test.com` | `USER` | `user1234` | Email verified (`email_verified = TRUE`) |
| `user2` | `user2@test.com` | `USER` | `user1234` | Email verified |
| `user3` | `user3@test.com` | `USER` | `user1234` | Email verified |
| `user4` | `user4@test.com` | `USER` | `user1234` | Email verified |
| `user5` | `user5@test.com` | `USER` | `user1234` | Email verified |

### 6.2. Operational Accounts (`OWNER` / `ADMIN` / `MANAGER` / `STAFF`)

- Privileged accounts are **never** hardcoded into public Flyway migrations.
- In local development, configure bootstrap credentials via environment variables in `backend/.env` / `infra/.env` (see template [infra/.example.env](../../infra/.example.env)) or assign roles in `user_role` for a local test user.
- To test admin endpoints, authenticate via `POST /api/v1/auth/login` to obtain a JWT access token.
