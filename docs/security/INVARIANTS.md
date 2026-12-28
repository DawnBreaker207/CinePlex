# Security & SRE Invariants (Bất biến Ngày 0)

Các bất biến này áp dụng bắt buộc cho mọi tính năng mới và mọi đợt refactor trên `CinePlex`:

1. **Auth & Kill-Switch**:
   - `app.security.enabled=false` **chỉ** được phép tồn tại dưới profile `local` / `dev` / `test`; mọi profile khác phải fail-fast khi khởi động (`SecurityPolicy`).
   - Không mở `permitAll()` rộng cho cả prefix chứa endpoint mutating hoặc dữ liệu riêng tư; chỉ mở đúng route public cần thiết.
   - Đăng nhập phải đi qua `LoginLockoutService` (Redis Lua atomic counter).

2. **Chống Double-Submit & Race Condition**:
   - Thanh toán, giữ ghế, áp voucher, bán vé tại quầy phải có cơ chế chống trùng lặp (Redis lock / `VelocityGuard` / idempotency) và kiểm tra ownership (`assertOwnedBy`) trước khi trả hoặc sửa dữ liệu user.
   - Không gọi callback/external gateway bên trong DB transaction.

3. **Bounds, Timeouts & Reliability**:
   - Phân trang API luôn bị chặn trần (`max-page-size: 100`).
   - Redis client timeout giữ ở mức thấp (`3000ms`), không để `60000ms` gây nghẹt thread pool.
   - External HTTP calls (VNPay, MoMo, Cloudinary, LLM) phải có timeout và circuit breaker/retry phù hợp (`resilience4j`).

4. **Observability & Bảo vệ Bí mật**:
   - Tuyệt đối không ghi mật khẩu, JWT, `vnp_SecureHash`, `secretKey`, hay PII nhạy cảm vào log hoặc API error response.
   - Không trả stack trace hay tên bảng/cột DB ra HTTP response.
