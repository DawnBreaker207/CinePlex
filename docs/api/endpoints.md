# CinePlex REST API Specification (`/api/v1/*`)

> Canonical REST endpoint reference, DTO contracts, RBAC rules, and idempotency guarantees between Backend and Frontend (`pageSize <= 100` enforced by `I3` / `BR-07`).

## Quick Navigation

- [Testing with Postman](#testing-with-postman)
- [Contract & DTO Standards](#contract--dto-standards-single-source-of-truth)
- [Authentication](#authentication)
- [Movies](#movies)
- [Theaters, Rooms & Room Tools](#theaters-rooms--room-tools)
- [Showtimes](#showtimes)
- [Seats](#seats)
- [Reservations, Check-in & Pickup](#reservations-check-in--pickup)
- [Combos & Counter Ops](#combos--counter-ops)
- [Campaigns & Dynamic Pricing](#campaigns--dynamic-pricing)
- [Payment & Refunds](#payment--refunds)
- [Dashboard & Reports](#dashboard--reports)
- [Users, Privacy & Permissions](#users-privacy--permissions)
- [Articles & Vouchers](#articles--vouchers)
- [Security, Realtime SSE, Audit, VietQR, TMDB, AI ML & Jobs](#security-realtime-sse-audit-vietqr-tmdb-ai-ml--jobs)

## Testing with Postman

Preconfigured collection for rapid API testing:

1. **Download:** [Collection](./../postman/Collection.json) and [Environment](./../postman/Environment.json).
2. **Import:** Open Postman -> Import -> select both files.
3. **Environment:** Select `CinePlex_Local`.
4. **Token:** Run `Auth > Login`; the test script automatically populates `{{access_token}}` for subsequent requests.

## Base Infrastructure & Idempotency

- **Local Development**: `http://localhost:8888`
- **API Version**: `v1`
- **Swagger / OpenAPI**: `/api/v1/swagger-ui.html` · OpenAPI JSON: `/api/v1/api-docs` · JWKS RS256: `/.well-known/jwks.json`
- **Idempotency (`I2`)**: Sensitive endpoints (`POST /api/v1/payment/create`, voucher redemption, counter sale) require `Idempotency-Key` (or business lock) — returning `409 CONFLICT` on duplicates and `503 SERVICE_UNAVAILABLE` on payment (`failClosed = true`) when Redis is unavailable.

## Contract & DTO Standards (Single Source of Truth)

All Frontend models, services, and enums must match these standards 1:1 (see [database-schema.md](../architecture/database-schema.md) §1 for full table/enum definitions):

- **Response Wrapper (`ApiRes<T>`)**: `{ code: number, message: string, data: T }`.
- **Pagination (`ResponsePage<T>`)**: `{ content: T[], pagination: { pageNumber: number, pageSize: number, totalElements: number, totalPages: number } }` via Spring `Pageable` (`page`, `size <= 100`, `sort=field,asc|desc`).
- **Soft-Delete & Active Flag (`BR-11`)**: `MovieResponse`, `TheaterResponse`, `ArticleResponse`, `RoomResponse`, `SeatTemplateResponse`, and `UserResponse` use `isActive: boolean`. Only `ReservationResponse` retains `isDeleted`.
- **Booking Identifiers**: Business code is `reservationCode: string` (`CP-YYMMDD-XXXXXX` / `CT-XXXXXXXX`); numeric DB keys are `id: number` / `seatInstanceId: number`.
- **Date, Time & Currency**:
  - Date: `"YYYY-MM-DD"` (`LocalDate`); Time: `"HH:mm:ss"` (`LocalTime`); Timestamp: ISO-8601 UTC (`Instant`).
  - Currency: VND (`number` / `BigDecimal`), calculated per seat type after voucher discount (`BR-12`).
- **Key DTOs**:
  - `ShowtimeResponse`: `id`, `movieId`, `movieTitle`, `moviePosterUrl`, `theaterId`, `theaterName`, `theaterLocation`, `roomId`, `roomName`, `showDate`, `showTime`, `endTime`, `price`, `vipPrice`, `status` (`ACTIVE` | `CANCELED`), `totalSeats`, `availableSeats`.
  - `ShowtimeRequest`: `{ movieId, theaterId, roomId?, showDate: "YYYY-MM-DD", showTime: "HH:mm:ss", price, vipPrice? }` (`vipPrice` defaults to `price + 10,000 VND`; `endTime` is server-computed as duration + 15m cleaning buffer).
  - `UserResponse`: `userId: number`, `username`, `email`, `avatar`, `address`, `phone`, `role: string[]`, `isActive: boolean`.
  - `TheaterResponse`: `id`, `name`, `location`, `isActive`, `showtime: number[]`.
  - `UserReservationResponse` (`/reservation/me`): `reservationCode`, `moviePoster`, `movieTitle`, `showtime: number`, `date`, `time`, `theater`, `seats: string[]`, `amount: number`.

## Response Formats

### Standard Response
```json
{
  "code": 200,
  "message": "Success",
  "data": { }
}
```

### Paginated Response
```json
{
  "code": 200,
  "message": "Success",
  "data": {
    "content": [ ],
    "pagination": {
      "pageNumber": 0,
      "pageSize": 20,
      "totalElements": 10,
      "totalPages": 1
    }
  }
}
```

## Authentication

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/register` | Register new user | Public |
| `GET` | `/api/v1/auth/verify-email?token=` | Verify email address | Public |
| `POST` | `/api/v1/auth/resend-verification?email=` | Resend verification email | Public |
| `POST` | `/api/v1/auth/forgot-password?email=` | Request password reset | Public |
| `POST` | `/api/v1/auth/reset-password` | Reset password with JSON body `{ "token": "...", "newPassword": "..." }` (min 8 chars) | Public |
| `POST` | `/api/v1/auth/login` | Login (`accessToken` + httpOnly refresh cookie) | Public |
| `POST` | `/api/v1/auth/logout` | Clear JWT session | Public |
| `POST` | `/api/v1/auth/refresh-token` | Rotate refresh token cookie & issue new access token | Public (Cookie) |
| `PUT` | `/api/v1/auth/password` | Self-service password change (revokes other sessions) | Authenticated |

## Movies

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/movie` | Get all active movies (filter via `MovieRequest` fields + Spring `Pageable`) | Public |
| `GET` | `/api/v1/movie/{id}` | Get movie by ID | Public |
| `GET` | `/api/v1/movie/filmId/{id}` | Get movie by external film ID | Public |
| `POST` | `/api/v1/movie` | Add movie (or reactivate inactive movie) | Admin |
| `PUT` | `/api/v1/movie/{id}` | Update movie | Admin |
| `DELETE` | `/api/v1/movie/{id}` | Soft-delete movie (`isActive = false`, `BR-11`) | Admin |

## Theaters, Rooms & Room Tools

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/theater` | Get all active theaters | Public |
| `GET` | `/api/v1/theater/{id}` | Get theater by ID | Public |
| `GET` | `/api/v1/theater/search?location={location}` | Search theaters by location | Public |
| `POST` | `/api/v1/theater` | Add theater | Admin |
| `PUT` | `/api/v1/theater/{id}` | Update theater | Admin |
| `DELETE` | `/api/v1/theater/{id}` | Soft-delete theater (`isActive = false`, `BR-11`) | Admin |
| `GET` | `/api/v1/rooms/theaters/{theaterId}` | Get rooms of a theater | Public |
| `GET` | `/api/v1/rooms/{id}` | Get room by ID | Public |
| `POST` | `/api/v1/rooms/theaters/{theaterId}` | Create room in theater | Admin |
| `PUT/DELETE` | `/api/v1/rooms/{id}` | Update or soft-delete room | Admin |
| `GET` | `/api/v1/rooms/templates` | List reusable room layout templates (`BL-07`) | Admin |
| `POST` | `/api/v1/rooms/{roomId}/clone` | Clone room layout | Admin |
| `POST` | `/api/v1/rooms/{roomId}/seats/merge` | Merge two adjacent seats into `COUPLE` | Admin |
| `POST` | `/api/v1/rooms/{roomId}/seats/split` | Split a `COUPLE` seat back into single seats | Admin |

## Showtimes

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/showtime?date={YYYY-MM-DD}` | Get showtimes by date (`ISO.DATE`) | Public |
| `GET` | `/api/v1/showtime/{id}` | Get showtime by ID | Public |
| `GET` | `/api/v1/showtime/movies/{movieId}` | Get showtimes by movie (`includePast=false` default filters `ACTIVE` & cutoff `BR-09`) | Public |
| `GET` | `/api/v1/showtime/theaters/{theaterId}` | Get showtimes by theater (`startDate`, `endDate`, `includePast=false`; sorted `showDate ASC, showTime ASC`) | Public |
| `GET` | `/api/v1/showtime/available?date={YYYY-MM-DD}` | Get upcoming `ACTIVE` showtimes from date | Public |
| `GET` | `/api/v1/showtime/available/movies/{movieId}?date={YYYY-MM-DD}` | Get upcoming `ACTIVE` showtimes for movie from date (`>= date` + cutoff `BR-09`) | Public |
| `POST` | `/api/v1/showtime` | Add showtime | Admin |
| `PUT` | `/api/v1/showtime/{id}` | Update showtime | Admin |
| `POST` | `/api/v1/showtime/{id}/cancel` | Cancel showtime (`status = CANCELED`, releases seats & triggers refunds) | Admin |
| `DELETE` | `/api/v1/showtime/{id}` | Delete showtime only if no `PENDING`/`CONFIRMED` reservations exist (otherwise conflict) | Admin |

## Seats

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/seats/showtime/{showtimeId}` | Get all seat instances with prices for a showtime | Public |
| `GET` | `/api/v1/seats/showtime/{showtimeId}/available` | Get available seats | Authenticated |
| `GET` | `/api/v1/seats/showtime/{showtimeId}/suggest` | Suggest adjacent seat groups (`BL-12`) | Public |
| `POST` | `/api/v1/seats/showtime/{showtimeId}/create` | Generate seat instances for a showtime | Admin |
| `GET` | `/api/v1/seats/reservation/showtime/{showtimeId}` | Get seat hold/booking projection for reservation flow | Authenticated |
| `POST` | `/api/v1/seats/saveAll` | Bulk update room seat templates | Admin |

## Reservations, Check-in & Pickup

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
| `POST` | `/api/v1/reservation/{reservationCode}/collect` | Confirm paper ticket pickup (`BL-02`) | Staff / Admin |

## Combos & Counter Ops

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/combos` | List active concession combos | Public |
| `GET` | `/api/v1/reservation/{reservationCode}/combos` | Get combos attached to a reservation | Owner |
| `PUT` | `/api/v1/reservation/{reservationCode}/combos` | Update combos attached to a pending reservation (`BR-12`) | Owner |
| `GET/POST/PUT` | `/api/v1/admin/combos` | List, create, and update concession combos | Manager / Admin |
| `PATCH` | `/api/v1/admin/combos/{id}/status` | Toggle combo active status | Manager / Admin |
| `POST` | `/api/v1/staff/combo-orders` | Sell standalone combo order at counter (`BL-01`) | Staff / Admin |
| `GET` | `/api/v1/staff/combo-orders/pending` | List combo orders awaiting pickup | Staff / Admin |
| `POST` | `/api/v1/staff/combo-orders/{orderCode}/collect` | Mark combo order collected | Staff / Admin |
| `GET` | `/api/v1/staff/orders/lookup` | Fast lookup by ticket or reservation code (`BL-02`) | Staff / Admin |
| `GET` | `/api/v1/staff/boxoffice/day` | Daily counter box-office summary (`BL-02`) | Staff / Admin |

## Campaigns & Dynamic Pricing

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/campaigns` | List active promotional campaigns | Public |
| `GET` | `/api/v1/campaigns/{id}` | Get active campaign detail | Public |
| `GET/POST/PUT/DELETE` | `/api/v1/admin/campaigns` | Manage campaigns (`per_user_limit`) | Manager / Admin |
| `POST/DELETE` | `/api/v1/admin/campaigns/{id}/articles/{articleId}` | Attach/detach article to campaign | Manager / Admin |
| `POST/DELETE` | `/api/v1/admin/campaigns/{id}/vouchers/{voucherId}` | Attach/detach voucher to campaign | Manager / Admin |
| `GET` | `/api/v1/pricing` | Get public seat-type pricing overview | Public |
| `GET` | `/api/v1/pricing/quote?showtimeId=` | Preview dynamic pricing breakdown for a showtime | Public |
| `GET/PUT` | `/api/v1/admin/pricing/base` | View/update base seat-type prices | Manager / Admin |
| `GET/POST/PUT/DELETE` | `/api/v1/admin/pricing/rules` | Manage dynamic pricing adjustment rules | Manager / Admin |

## Payment & Refunds

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/payment/create` | Create payment URL (`@DistributedIdempotent(failClosed = true)`, validates hold + cutoff + seat locks) | Authenticated |
| `GET` | `/api/v1/payment/callback/{provider}` | Gateway redirect callback (`txnRef` lookup) | Public |
| `POST` | `/api/v1/payment/re-check/{provider}/{reservationCode}` | Manual payment status re-check | Authenticated |
| `GET` | `/api/v1/payment/me/transactions` | Current user's payment transaction history (`BL-05`) | Authenticated |
| `GET` | `/api/v1/payment/refunds/pending` | List pending refund requests (`BR-03`) | Admin / Finance |
| `GET` | `/api/v1/payment/failed` | List failed payments | Admin / Finance |
| `POST` | `/api/v1/payment/refunds/{reservationCode}/approve` | Approve refund (`BR-03`) | Admin / Finance |
| `POST` | `/api/v1/payment/refunds/{reservationCode}/reject` | Reject refund (`BR-03`) | Admin / Finance |

## Dashboard & Reports

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/dashboard/metrics` | Revenue (rollup `< today` + live `today`), tickets, showtimes (`startDate`, `endDate`, `movieId`, `theaterId`) | Admin |
| `GET` | `/api/v1/dashboard/revenue` | Revenue time-series | Admin |
| `GET` | `/api/v1/dashboard/top-movies` | Top movies by tickets/revenue | Admin |
| `GET` | `/api/v1/dashboard/top-theaters` | Top theaters by tickets/revenue | Admin |
| `GET` | `/api/v1/dashboard/payment-distribution` | Payment method breakdown | Admin |
| `GET` | `/api/v1/report/export/{format}?from=&to=` | Export PDF/Excel report | Admin |
| `POST` | `/api/v1/cloudinary/upload` | Upload verified image (`BR-08`) | Authenticated / Admin |

## Users, Privacy & Permissions

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/user` | Get all users | Admin |
| `GET` | `/api/v1/user/{id}` | Get own user by ID; ADMIN/OWNER may view any user | Self / Admin |
| `GET` | `/api/v1/user/email/{email}` | Get own user by email; ADMIN/OWNER may view any user | Self / Admin |
| `POST` | `/api/v1/user/batch` | Get users by IDs (`@NotEmpty @Size(max = 100)`) | Admin |
| `PUT` | `/api/v1/user/update/{id}/status` | Toggle `isActive` status | Admin |
| `PUT` | `/api/v1/user/update/{id}/profile` | Update user profile (`username`, `address`, `phone`) | Own profile |
| `POST` | `/api/v1/user/me/avatar` | Upload profile image as multipart field `image` (PNG/JPEG/GIF/WebP, max 10MB) | Authenticated |
| `GET/PUT` | `/api/v1/user/me/notification-preferences` | Read/update marketing & reminder preferences (`BL-06`) | Authenticated |
| `POST` | `/api/v1/user/me/terms-accept` | Record accepted terms version & timestamp (`BL-06`) | Authenticated |
| `DELETE` | `/api/v1/user/me` | Self-delete & anonymize user + booking PII (Decree 13/2023/ND-CP) | Authenticated |
| `GET` | `/api/v1/user/role/{roleName}` | Get a role | Admin |
| `GET` | `/api/v1/user/role/existed/{roleName}` | Check whether a role exists | Admin |
| `POST` | `/api/v1/permissions/grant` | Grant granular `PermissionKey` to user | Owner |
| `POST` | `/api/v1/permissions/revoke` | Revoke granular `PermissionKey` from user | Owner |
| `GET` | `/api/v1/permissions/user/{userId}` | List granted permissions for user | Admin / Owner |

## Articles & Vouchers

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/article` | Get active articles | Public |
| `GET` | `/api/v1/article/{id}` | Get article by ID | Public |
| `POST/PUT/DELETE` | `/api/v1/article` | Manage articles (`DELETE` sets `isActive = false`, `BR-11`) | Admin |
| `GET` | `/api/v1/voucher` | List vouchers | Public / Admin |
| `GET` | `/api/v1/voucher/{code}` | Find voucher by code | Public / Admin |
| `POST` | `/api/v1/voucher/calculate` | Calculate voucher discount (`BR-05`) | Authenticated |
| `POST/PUT/DELETE` | `/api/v1/voucher` | Create/update/archive (`ARCHIVED`) & maker-checker approve (`BR-05`) | Admin |

## Security, Realtime SSE, Audit, VietQR, TMDB, AI ML & Jobs

| Method | Endpoint | Description | Access |
| :--- | :--- | :--- | :--- |
| `GET` | `/.well-known/jwks.json` | Active & verify-only RS256 public JWKs | Public |
| `GET` | `/api/v1/auth/mfa/status` | Check current user 2FA TOTP status | Authenticated |
| `POST` | `/api/v1/auth/mfa/setup` | Generate Base32 secret & `otpauth://` URI | Authenticated |
| `POST` | `/api/v1/auth/mfa/enable` | Verify 6-digit code & return 8 backup codes | Authenticated |
| `POST` | `/api/v1/auth/mfa/disable` | Disable 2FA with TOTP/backup code | Authenticated |
| `POST` | `/api/v1/auth/mfa/backup-codes/regenerate` | Regenerate SHA-256 hashed backup codes | Authenticated |
| `POST` | `/api/v1/notification/subscribe/showtime/{showtimeId}/token` | Issue short-lived SSE subscription token | Authenticated |
| `GET` | `/api/v1/notification/subscribe/showtime/{showtimeId}` | Open realtime SSE seat-map stream | Public (Token-guarded when enabled) |
| `GET` | `/api/v1/audit-logs/cursor` | O(1) keyset-cursor audit log pagination (`beforeId`, `size`) | Manager / Admin / Owner |
| `GET` | `/api/v1/audit-logs/verify` | Verify SHA-256 hash chain integrity | Admin / Owner |
| `GET` | `/api/v1/payment/vietqr/qr?txnRef=&amount=` | Build EMVCo VietQR payload & PNG base64 | Authenticated |
| `POST` | `/api/v1/payment/callback/vietqr` | Generic VietQR webhook (HMAC-SHA256 + 5m window + Redis nonce) | Public (Signed) |
| `GET` | `/api/v1/movie/tmdb/search` | TMDB search via backend proxy | Manager / Admin / Owner |
| `GET` | `/api/v1/movie/tmdb/{tmdbId}` | TMDB detail via backend proxy | Manager / Admin / Owner |
| `GET` | `/api/v1/ai/recommendations` | Personalized movie recommendations (uses authenticated JWT user) | Public / Authenticated |
| `DELETE` | `/api/v1/ai/chat` | Clear Redis-backed AI chat memory | Manager / Admin / Owner |
| `GET` | `/api/v1/ai/flags` | List anomaly flags (scalper/voucher abuse) | Manager / Admin / Owner |
| `GET` | `/api/v1/ai/analytics/segments` | K-Means++ customer demand segments | Manager / Admin / Owner |
| `GET` | `/api/v1/admin/jobs` | List batch jobs and last Redis-backed run statuses | Admin / Owner |
| `POST` | `/api/v1/admin/jobs/{name}/run` | Trigger a batch job manually (`409` if distributed lock is held) | Admin / Owner |
