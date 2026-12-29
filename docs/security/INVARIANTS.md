# Security & SRE Invariants (Bất biến Ngày 0)

Các bất biến này (`I1`–`I4`) áp dụng bắt buộc cho mọi tính năng mới và mọi đợt refactor trên `CinePlex`:

1. **`I1` — Auth, Crypto, MFA, Kill-Switch & Upload**:
   - `app.security.enabled=false` **chỉ** được phép tồn tại dưới profile `local` / `dev` / `test`; mọi profile khác phải fail-fast khi khởi động (`SecurityPolicy`).
   - JWT ký bằng **RS256** qua `DatabaseJwkSource` (`V28__rs256_jwks_and_totp_mfa.sql`), private key mã hóa AES-256-GCM qua `SecretEnvelope`, public keys xuất tại `GET /.well-known/jwks.json`, kiểm tra `iss`/`aud`.
   - `TokenRevocationService` (`auth:revoked:sub:{userId}`) thu hồi access token tức thì khi khóa tài khoản / đổi mật khẩu / reset mật khẩu.
   - TOTP MFA (RFC 6238) + backup codes SHA-256: bắt buộc với `ADMIN`/`OWNER` ở `prod` (`app.mfa.enforce-admins: true`), tắt bắt buộc ở `local`/`dev`, opt-in cho các role khác.
   - Không mở `permitAll()` rộng cho cả prefix chứa endpoint mutating hoặc dữ liệu riêng tư; chỉ mở đúng route public cần thiết (`GET /api/v1/notification/subscribe/showtime/**`, `GET /.well-known/jwks.json`, `POST /api/v1/payment/callback/vietqr`).
   - Đăng nhập phải đi qua `LoginLockoutService` (**khóa kép Account + IP** bằng Redis Lua atomic).
   - Mọi file upload phải kiểm tra magic-bytes qua `FileSignatureValidator` trước khi nén (`ImageOptimizer`) và lưu qua `FileStoragePort`.

2. **`I2` — Chống Double-Submit, Anti-Replay & Race Condition**:
   - Thanh toán (`POST /api/v1/payment/create`, `@DistributedIdempotent(failClosed = true)` trả `409 CONFLICT` khi trùng và `503 SERVICE_UNAVAILABLE` khi Redis lỗi), giữ ghế, áp voucher, bán vé tại quầy phải có cơ chế chống trùng lặp (`VelocityGuard` atomic Lua script / idempotency) và kiểm tra ownership (`assertOwnedBy`).
   - Webhook VietQR (`POST /api/v1/payment/callback/vietqr`) bắt buộc kiểm tra HMAC-SHA256 constant-time, cửa sổ thời gian ±5 phút và single-use Redis nonce (`vietqr:nonce:*`).
   - Không gọi callback/external gateway bên trong DB `@Transactional`; dùng Outbox + `AfterCommit.run(...)`.

3. **`I3` — Bounds, Timeouts, SSRF & Reliability**:
   - Phân trang API luôn bị chặn trần (`max-page-size: 100`, `@PageSpec`).
   - `ClientIps` chỉ tin `X-Forwarded-For` / `X-Real-IP` từ proxy nằm trong `app.security.trusted-proxies`.
   - URL outbound phải đi qua `SsrfValidator` (chặn loopback, RFC1918, link-local, metadata `169.254.169.254`).
   - Redis client timeout giữ ở mức thấp (`3000ms`), external HTTP calls có timeout và Resilience4j `CircuitBreaker` + `Bulkhead` (`vnpay`, `momo`, `vietqr`, `storage`, `mail`, `ai`).
   - Kết nối SSE có heartbeat 20s (`SseHeartbeatJob`) ở backend và watchdog 45s (`ZombieSocketWatchdog`) ở frontend.

4. **`I4` — Audit Integrity, Observability, CSP & Bảo vệ Bí mật**:
   - `audit_log` là append-only (DB triggers chặn UPDATE/DELETE) và được nối chuỗi hash SHA-256 (`prev_hash`, `entry_hash`, `V29`) thông qua `AuditBatchWriter`; kiểm chứng toàn vẹn qua `GET /api/v1/audit-logs/verify`.
   - Nginx enforce CSP whitelist (`infra/nginx/security-headers.conf`) và Spring Security headers (`X-Frame-Options: DENY`, `nosniff`, `Referrer-Policy`, `Permissions-Policy`, HSTS).
   - Tuyệt đối không ghi mật khẩu, JWT, `vnp_SecureHash`, `secretKey`, hay PII nhạy cảm vào log hoặc API error response.
   - Không trả stack trace hay tên bảng/cột DB ra HTTP response. `application-prod.yml` tắt Swagger/OpenAPI và giới hạn Actuator exposure (`health`, `info`).
