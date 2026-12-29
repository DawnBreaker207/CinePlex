# Tài khoản Demo & URL Cục bộ (`docs/operations/dev-accounts.md`)

> Chỉ dùng cho môi trường `dev,local`. Tuyệt đối không đưa mật khẩu thật của môi trường staging/production vào tài liệu hoặc Git.

## 1. Tài khoản khách hàng (Seed sẵn từ `V100__seed_demo.sql`)

| Username | Email | Role | Mật khẩu local | Ghi chú |
| --- | --- | --- | --- | --- |
| `user1` | `user1@test.com` | `USER` | `user1234` | Đã xác thực email (`email_verified = TRUE`) |
| `user2` | `user2@test.com` | `USER` | `user1234` | Đã xác thực email |
| `user3` | `user3@test.com` | `USER` | `user1234` | Đã xác thực email |
| `user4` | `user4@test.com` | `USER` | `user1234` | Đã xác thực email |
| `user5` | `user5@test.com` | `USER` | `user1234` | Đã xác thực email |

## 2. Tài khoản vận hành (`OWNER` / `ADMIN` / `MANAGER` / `STAFF`)

- Các tài khoản đặc quyền **không** seed cứng vào migration công khai.
- Ở môi trường local, cấu hình bootstrap qua biến môi trường trong `backend/.env` / `infra/.env` (tham chiếu mẫu [infra/.example.env](../../infra/.example.env)) hoặc gán role trong bảng `user_role` cho user thử nghiệm cục bộ.
- Khi kiểm thử API quản trị, đăng nhập qua `POST /api/v1/auth/login` để lấy JWT access token.

## 3. URL truy cập nhanh (Local)

| Dịch vụ | URL |
| --- | --- |
| **Client Web (Đặt vé)** | `http://localhost:4200` |
| **Admin Dashboard** | `http://localhost:4200/admin` |
| **POS Bán vé tại quầy** | `http://localhost:4200/admin/counter-sale` |
| **Audit Logs (Keyset Cursor)** | `http://localhost:4200/admin/audit` |
| **Swagger UI (Backend API)** | `http://localhost:8888/api/v1/swagger-ui.html` |
| **Actuator Health** | `http://localhost:8888/api/v1/actuator/health` |
