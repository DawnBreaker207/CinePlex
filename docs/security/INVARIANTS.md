# Security & SRE Invariants (Bất biến Ngày 0)

Các bất biến này (`I1`–`I4`) áp dụng bắt buộc cho mọi tính năng mới và mọi đợt refactor trên `CinePlex`:

1. **`I1` — Auth, Kill-Switch & Upload**:
   - `app.security.enabled=false` **chỉ** được phép tồn tại dưới profile `local` / `dev` / `test`; mọi profile khác phải fail-fast khi khởi động (`SecurityPolicy`).
   - Không mở `permitAll()` rộng cho cả prefix chứa endpoint mutating hoặc dữ liệu riêng tư; chỉ mở đúng route public cần thiết (ví dụ `GET /api/v1/notification/subscribe/showtime/**`).
   - Đăng nhập phải đi qua `LoginLockoutService` (Redis Lua atomic counter).
   - Mọi file upload phải kiểm tra magic-bytes qua `FileSignatureValidator` trước khi lưu/đẩy lên Cloudinary.

2. **`I2` — Chống Double-Submit & Race Condition**:
   - Thanh toán (`POST /api/v1/payment/create`, `@DistributedIdempotent(failClosed = true)` trả `409 CONFLICT` khi trùng và `503 SERVICE_UNAVAILABLE` khi Redis lỗi), giữ ghế, áp voucher, bán vé tại quầy phải có cơ chế chống trùng lặp (Redis lock / `VelocityGuard` / idempotency) và kiểm tra ownership (`assertOwnedBy`) trước khi trả hoặc sửa dữ liệu user.
   - Không gọi callback/external gateway bên trong DB `@Transactional`; dùng Outbox + `AfterCommit.run(...)`.

3. **`I3` — Bounds, Timeouts & Reliability**:
   - Phân trang API luôn bị chặn trần (`max-page-size: 100`).
   - Redis client timeout giữ ở mức thấp (`3000ms`), không để `60000ms` gây nghẹt thread pool.
   - External HTTP calls (VNPay, MoMo, Cloudinary, LLM) phải có timeout và circuit breaker/retry phù hợp (`resilience4j`).
   - Kết nối SSE có heartbeat 20s (`SseHeartbeatJob`) ở backend và watchdog 45s (`ZombieSocketWatchdog`) ở frontend.

4. **`I4` — Observability, CSP & Bảo vệ Bí mật**:
   - Nginx enforce CSP whitelist (`infra/nginx/security-headers.conf`) và các security headers chuẩn.
   - Tuyệt đối không ghi mật khẩu, JWT, `vnp_SecureHash`, `secretKey`, hay PII nhạy cảm vào log hoặc API error response.
   - Không trả stack trace hay tên bảng/cột DB ra HTTP response.
