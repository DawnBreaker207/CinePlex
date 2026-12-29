## 📖 Đặc tả API (`/api/v1/*`)

Tài liệu tham chiếu toàn bộ REST endpoints và hợp đồng dữ liệu chuẩn giữa Backend & Frontend của hệ thống CinePlex (giới hạn phân trang tối đa `size <= 100` theo bất biến `I3` / `BR-07`).

## 🚀 Điều hướng nhanh

- [🧪 Kiểm thử với Postman](#postman)
- [📐 Quy chuẩn Contract & DTO](#contracts)
- [🔑 Xác thực (Auth)](#authentication)
- [🎬 Phim (Movies)](#movies)
- [🏛️ Cụm rạp (Theaters)](#theaters)
- [📅 Suất chiếu (Showtimes)](#showtimes)
- [💺 Ghế (Seats)](#seats)
- [🎟️ Đặt vé (Reservations)](#reservation)
- [💳 Thanh toán (Payments)](#payment)
- [📊 Thống kê (Dashboard)](#dashboard)
- [📈 Báo cáo (Reports)](#report)
- [🧑 Người dùng (Users)](#users)
- [📤 Tải tệp (Upload)](#upload)
- [📝 Bài viết & Voucher](#articles)

---

## <span id="postman"></span> 🧪 Kiểm thử với Postman

Bộ sưu tập cấu hình sẵn giúp kiểm thử API nhanh chóng:

1. **Tải về:** [Collection](./../postman/Collection.json) và [Environment](./../postman/Environment.json).
2. **Import:** Mở Postman → Import → Chọn cả 2 file.
3. **Environment:** Chọn `CinePlex_Local`.
4. **Token:** Chạy request `Auth > Login`; script đi kèm sẽ tự động cập nhật biến `{{access_token}}` cho các request tiếp theo.

---

## 📌 Hạ tầng cơ sở & Idempotency

- **Local Development**: `http://localhost:8888`
- **API Version**: `v1`
- **Swagger / OpenAPI**: `/swagger-ui.html` · OpenAPI JSON: `/api-docs` · JWKS RS256: `/.well-known/jwks.json`
- **Idempotency (`I2`)**: Các endpoint nhạy cảm (`POST /api/v1/payment/create`, áp voucher, bán vé tại quầy) sử dụng header `Idempotency-Key` (hoặc khóa nghiệp vụ) — trả `409 CONFLICT` nếu gửi trùng, và `503 SERVICE_UNAVAILABLE` đối với thanh toán (`failClosed = true`) khi Redis gián đoạn.

---

## <span id="contracts"></span> 📐 Quy chuẩn Contract & DTO (Single Source of Truth)

Mọi model, service và enum trên Frontend phải khớp 1:1 với các quy chuẩn sau (chi tiết bảng & enum xem tại [database-schema.md](../architecture/database-schema.md) §1):

- **Response Wrapper (`ApiRes<T>`)**: `{ code: number, message: string, data: T }`.
- **Pagination (`ResponsePage<T>`)**: `{ content: T[], pagination: { pageNumber: number, pageSize: number, totalElements: number, totalPages: number } }`. Tham số phân trang dùng chuẩn Spring `Pageable`: `page`, `size` (`<= 100`), `sort=field,asc|desc` (tránh gửi `sortBy`/`sortDirection` ở các endpoint không dùng custom filter).
- **Soft-delete & Active Flag (`BR-11`)**: `MovieResponse`, `TheaterResponse`, `ArticleResponse`, `RoomResponse`, `SeatTemplateResponse`, `UserResponse` dùng `isActive: boolean` (không dùng `isDeleted`). Chỉ `ReservationResponse` giữ `isDeleted`.
- **Định danh đặt vé**: Mã đơn đặt vé là `reservationCode: string` (`CP-YYMMDD-XXXXXX` / `CT-XXXXXXXX`) trong `ReservationResponse`, `UserReservationResponse`, `ReservationInitResponse`, `PaymentRefundDTO`; khóa ngoại DB số nguyên là `id: number` / `seatInstanceId: number`.
- **Định dạng ngày giờ & Tiền tệ**:
  - Ngày: `"YYYY-MM-DD"` (`LocalDate`); Giờ: `"HH:mm:ss"` (`LocalTime`); Timestamp: ISO-8601 UTC (`Instant`).
  - Tiền tệ: VND số nguyên/decimal (`number`), tính đúng theo giá từng ghế và sau voucher (`BR-12`).
- **DTO chính cần khớp**:
  - `ShowtimeResponse`: `id`, `movieId`, `movieTitle`, `moviePosterUrl`, `theaterId`, `theaterName`, `theaterLocation`, `roomId`, `roomName`, `showDate`, `showTime`, `endTime`, `price`, `vipPrice`, `status` (`ACTIVE` | `CANCELED`), `totalSeats`, `availableSeats`.
  - `ShowtimeRequest`: `{ movieId, theaterId, roomId?, showDate: "YYYY-MM-DD", showTime: "HH:mm:ss", price, vipPrice? }`.
    `vipPrice` mặc định là `price + 10.000 VND` nếu bỏ trống; `endTime` do server tính theo thời lượng phim cộng 15 phút dọn phòng.
  - `UserResponse`: `userId: number`, `username`, `email`, `avatar`, `address`, `phone`, `role: string[]`, `isActive: boolean`.
  - `TheaterResponse`: `id`, `name`, `location`, `isActive`, `showtime: number[]` (mảng ID suất chiếu).
  - `UserReservationResponse` (`/reservation/me`): `reservationCode`, `moviePoster`, `movieTitle`, `showtime: number`, `date`, `time`, `theater`, `seats: string[]`, `amount: number`.

---

## 📦 Response Formats

<details>
<summary><b>Standard Response</b></summary>

```json
{
  "code": 200,
  "message": "Success",
  "data": { ... }
}
```

</details>

<details>
<summary><b>Paginated Response</b></summary>

```json
{
  "code": 200,
  "message": "Success",
  "data": {
    "content": [ ... ],
    "pagination": {
      "pageNumber": 0,
      "pageSize": 20,
      "totalElements": 10,
      "totalPages": 1
    }
  }
}
```

</details>

### <span id="authentication"></span> 🔑 Authentication

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/register` | Register new user | Public |
| `GET` | `/api/v1/auth/verify-email?token=` | Verify email address | Public |
| `POST` | `/api/v1/auth/resend-verification?email=` | Resend verification email | Public |
| `POST` | `/api/v1/auth/forgot-password?email=` | Request password reset | Public |
| `POST` | `/api/v1/auth/reset-password` | Reset password with JSON body `{ "token": "...", "newPassword": "..." }` (minimum 8 characters) | Public |
| `POST` | `/api/v1/auth/login` | Login (`accessToken` + httpOnly refresh cookie) | Public |
| `POST` | `/api/v1/auth/logout` | Clear JWT session | Public |
| `POST` | `/api/v1/auth/refresh-token` | Rotate refresh token cookie & issue new access token | Public (Cookie) |

### <span id="movies"></span> 🎬 Movies

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/movie` | Get all active movies (filter via `MovieRequest` fields + Spring `Pageable`) | Public |
| `GET` | `/api/v1/movie/{id}` | Get movie by ID | Public |
| `GET` | `/api/v1/movie/filmId/{id}` | Get movie by external film ID | Public |
| `POST` | `/api/v1/movie` | Add movie (or reactivate inactive movie) | Admin |
| `PUT` | `/api/v1/movie/{id}` | Update movie | Admin |
| `DELETE` | `/api/v1/movie/{id}` | Soft-delete movie (`isActive = false`, `BR-11`) | Admin |

### <span id="theaters"></span> 🏛️ Theaters, Rooms & Seat Templates

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/theater` | Get all active theaters | Public |
| `GET` | `/api/v1/theater/{id}` | Get theater by ID | Public |
| `GET` | `/api/v1/theater/search?location={location}` | Search theaters by location | Public |
| `POST` | `/api/v1/theater` | Add theater | Admin |
| `PUT` | `/api/v1/theater/{id}` | Update theater | Admin |
| `DELETE` | `/api/v1/theater/{id}` | Soft-delete theater (`isActive = false`, `BR-11`) | Admin |
| `GET` | `/api/v1/rooms/theater/{theaterId}` | Get rooms of a theater | Public |
| `POST/PUT/DELETE` | `/api/v1/rooms` | Manage rooms & seat templates | Admin |

### <span id="showtimes"></span> 📅 Showtimes

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/showtime?date={YYYY-MM-DD}` | Get showtimes by date (`ISO.DATE`) | Public |
| `GET` | `/api/v1/showtime/{id}` | Get showtime by ID | Public |
| `GET` | `/api/v1/showtime/movies/{movieId}` | Get showtimes by movie (`includePast=false` default filters `ACTIVE` & cutoff `BR-09`) | Public |
| `GET` | `/api/v1/showtime/theaters/{theaterId}` | Get showtimes by theater (`startDate`, `endDate`, `includePast=false` default; sorted `showDate ASC, showTime ASC`) | Public |
| `GET` | `/api/v1/showtime/available?date={YYYY-MM-DD}` | Get upcoming `ACTIVE` showtimes from date | Public |
| `GET` | `/api/v1/showtime/available/movies/{movieId}?date={YYYY-MM-DD}` | Get upcoming `ACTIVE` showtimes for movie from date (`>= date` + cutoff `BR-09`) | Public |
| `POST` | `/api/v1/showtime` | Add showtime | Admin |
| `PUT` | `/api/v1/showtime/{id}` | Update showtime | Admin |
| `POST` | `/api/v1/showtime/{id}/cancel` | Cancel showtime (`status = CANCELED`, releases seats & triggers refunds) | Admin |
| `DELETE` | `/api/v1/showtime/{id}` | Delete showtime chưa có reservation `PENDING`/`CONFIRMED` (ngược lại trả conflict) | Admin |

### <span id="seats"></span> 💺 Seats

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/seats/showtimes/{showtimeId}` | Get all seat instances with prices for a showtime | Public |
| `GET` | `/api/v1/seats/showtimes/{showtimeId}/available` | Get available seats | Authenticated |
| `GET` | `/api/v1/seats/reservation/{reservationCode}` | Get seats by reservation | Authenticated |

### <span id="reservation"></span> 🎟️ Reservations & Check-in

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/reservation` | Get all reservations (paginated `ReservationFilterRequest`) | Admin |
| `GET` | `/api/v1/reservation/{reservationCode}` | Get reservation by code | Owner / Staff / Admin |
| `GET` | `/api/v1/reservation/me?status=&page=&size=` | Get current user's reservations (`UserReservationResponse`) | Authenticated |
| `GET` | `/api/v1/reservation/{reservationCode}/restore` | Restore live Redis hold | Owner |
| `POST` | `/api/v1/reservation/init` | Init hold session (enforces `ACTIVE` & 15m cutoff `BR-09`) | Authenticated |
| `POST` | `/api/v1/reservation/seatHold` | Hold seats on Redis | Authenticated |
| `POST` | `/api/v1/reservation/{reservationCode}/voucher?code=` | Apply voucher & sync hold/seat-lock TTL (`BR-01`, `BR-05`) | Owner |
| `POST` | `/api/v1/reservation/confirm/{reservationCode}` | Confirm reservation | Authenticated |
| `POST` | `/api/v1/reservation/{reservationCode}/cancel` | Cancel `PENDING` reservation | Owner |
| `POST` | `/api/v1/reservation/staff/counter-sale` | Box-office instant sale (`BR-10`: `ACTIVE`, `<= +20m`, no Redis lock, creates `PAID` payment) | Staff / Admin |
| `POST` | `/api/v1/reservation/{reservationCode}/checkin` | Gate entry check-in (`-30m .. +20m` window) | Staff / Admin |

### <span id="payment"></span> 💳 Payment & Refunds

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/payment/create` | Create payment URL (`@DistributedIdempotent(failClosed = true)`, validates hold + cutoff + seat locks) | Authenticated |
| `GET` | `/api/v1/payment/callback/{provider}` | Gateway redirect callback (`txnRef` lookup) | Public |
| `POST` | `/api/v1/payment/re-check/{provider}/{reservationCode}` | Manual payment status re-check | Authenticated |
| `GET` | `/api/v1/payment/refunds/pending` | List pending refund requests (`BR-03`) | Admin / Finance |
| `GET` | `/api/v1/payment/failed` | List failed payments | Admin / Finance |
| `POST` | `/api/v1/payment/refunds/{reservationCode}/approve` | Approve refund (`BR-03`) | Admin / Finance |
| `POST` | `/api/v1/payment/refunds/{reservationCode}/reject` | Reject refund (`BR-03`) | Admin / Finance |

### <span id="articles"></span> 📝 Articles & Vouchers

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/article` | Get active articles | Public |
| `GET` | `/api/v1/article/{id}` | Get article by ID | Public |
| `POST/PUT/DELETE` | `/api/v1/article` | Manage articles (`DELETE` sets `isActive = false`, `BR-11`) | Admin |
| `GET` | `/api/v1/voucher` | List vouchers | Public / Admin |
| `GET` | `/api/v1/voucher/{code}` | Find voucher by code | Public / Admin |
| `POST` | `/api/v1/voucher/calculate` | Calculate voucher discount (`BR-05`) | Authenticated |
| `POST/PUT/DELETE` | `/api/v1/voucher` | Create/update/archive (`ARCHIVED`) & maker-checker approve (`BR-05`) | Admin |

### <span id="dashboard"></span> 📊 Dashboard

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/dashboard/metrics` | Revenue, tickets, showtimes (`startDate`, `endDate`, `movieId`, `theaterId`) | Admin |
| `GET` | `/api/v1/dashboard/revenue` | Revenue time-series | Admin |
| `GET` | `/api/v1/dashboard/top-movies` | Top movies by tickets/revenue | Admin |
| `GET` | `/api/v1/dashboard/top-theaters` | Top theaters by tickets/revenue | Admin |
| `GET` | `/api/v1/dashboard/payment-distribution` | Payment method breakdown | Admin |

### <span id="report"></span> 📈 Report & Upload & Users

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/report/export/{format}?from=&to=` | Export PDF/Excel report | Admin |
| `POST` | `/api/v1/cloudinary/upload` | Upload verified image (`BR-08`) | Authenticated / Admin |
| `GET` | `/api/v1/user` | Get all users | Admin |
| `GET` | `/api/v1/user/{id}` | Get own user by ID; ADMIN/OWNER may view any user | Self / Admin |
| `GET` | `/api/v1/user/email/{email}` | Get own user by email; ADMIN/OWNER may view any user | Self / Admin |
| `POST` | `/api/v1/user/batch` | Get users by IDs | Admin |
| `PUT` | `/api/v1/user/update/{id}/status` | Toggle `isActive` status | Admin |
| `PUT` | `/api/v1/user/update/{id}/profile` | Update user profile (`username`, `address`, `phone`) | Own profile |
| `POST` | `/api/v1/user/me/avatar` | Upload profile image as multipart field `image` (PNG/JPEG/GIF/WebP, max 10MB) | Authenticated |
| `GET` | `/api/v1/user/role/{roleName}` | Get a role | Admin |
| `GET` | `/api/v1/user/role/existed/{roleName}` | Check whether a role exists | Admin |

### 🔐 RS256 JWKS, TOTP MFA, Audit Chain, VietQR, TMDB & AI ML (`Pha 3–4`)

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `GET` | `/.well-known/jwks.json` | Active & verify-only RS256 public JWKs | Public |
| `GET` | `/api/v1/auth/mfa/status` | Check current user 2FA TOTP status | Authenticated |
| `POST` | `/api/v1/auth/mfa/setup` | Generate Base32 secret & `otpauth://` URI | Authenticated |
| `POST` | `/api/v1/auth/mfa/enable` | Verify 6-digit code & return 8 backup codes | Authenticated |
| `POST` | `/api/v1/auth/mfa/disable` | Disable 2FA with TOTP/backup code | Authenticated |
| `POST` | `/api/v1/auth/mfa/backup-codes/regenerate` | Regenerate SHA-256 hashed backup codes | Authenticated |
| `GET` | `/api/v1/audit-logs/verify` | Verify SHA-256 hash chain integrity | Admin / Owner |
| `GET` | `/api/v1/payment/vietqr/qr?txnRef=&amount=` | Build EMVCo VietQR payload & PNG base64 | Authenticated |
| `POST` | `/api/v1/payment/callback/vietqr` | Generic VietQR webhook (HMAC-SHA256 + 5m window + Redis nonce) | Public (Signed) |
| `GET` | `/api/v1/movie/tmdb/search` | TMDB search via backend proxy | Manager / Admin / Owner |
| `GET` | `/api/v1/movie/tmdb/{tmdbId}` | TMDB detail via backend proxy | Manager / Admin / Owner |
| `GET` | `/api/v1/ai/recommendations` | Personalized movie recommendations (uses authenticated JWT user) | Public / Authenticated |
| `DELETE` | `/api/v1/ai/chat` | Clear Redis-backed AI chat memory | Manager / Admin / Owner |
| `GET` | `/api/v1/ai/flags` | List anomaly flags (scalper/voucher abuse) | Manager / Admin / Owner |
| `GET` | `/api/v1/ai/analytics/segments` | K-Means++ customer demand segments | Manager / Admin / Owner |
