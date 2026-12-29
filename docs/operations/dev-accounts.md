# Demo Accounts & Local URLs (`docs/operations/dev-accounts.md`)

> Strictly for `dev,local` environments; never store staging or production credentials in documentation or Git.

## 1. Seeded Customer Accounts (`V100__seed_demo.sql`)

| Username | Email | Role | Local Password | Notes |
| --- | --- | --- | --- | --- |
| `user1` | `user1@test.com` | `USER` | `user1234` | Email verified (`email_verified = TRUE`) |
| `user2` | `user2@test.com` | `USER` | `user1234` | Email verified |
| `user3` | `user3@test.com` | `USER` | `user1234` | Email verified |
| `user4` | `user4@test.com` | `USER` | `user1234` | Email verified |
| `user5` | `user5@test.com` | `USER` | `user1234` | Email verified |

## 2. Operational Accounts (`OWNER` / `ADMIN` / `MANAGER` / `STAFF`)

- Privileged accounts are **never** hardcoded into public Flyway migrations.
- In local development, configure bootstrap credentials via environment variables in `backend/.env` / `infra/.env` (see template [infra/.example.env](../../infra/.example.env)) or assign roles in `user_role` for a local test user.
- To test admin endpoints, authenticate via `POST /api/v1/auth/login` to obtain a JWT access token.

## 3. Quick-Access Local URLs

| Service | URL |
| --- | --- |
| **Client Web (Booking)** | `http://localhost:4200` |
| **Admin Dashboard** | `http://localhost:4200/admin` |
| **POS Counter Sale** | `http://localhost:4200/admin/counter-sale` |
| **Audit Logs (Keyset Cursor)** | `http://localhost:4200/admin/audit` |
| **Swagger UI (Backend API)** | `http://localhost:8888/api/v1/swagger-ui.html` |
| **Actuator Health** | `http://localhost:8888/api/v1/actuator/health` |
