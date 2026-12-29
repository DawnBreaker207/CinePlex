# Đặc tả Kiến trúc Hệ thống CinePlex

CinePlex được thiết kế theo kiến trúc **Modular Monolith** (Java 21 · Spring Boot 3.5.3 · 10 Maven modules `dawn-*`). Kiến trúc này đảm bảo ranh giới domain chặt chẽ như microservices nhưng vẫn giữ được sự đơn giản khi triển khai một runtime duy nhất và một cơ sở dữ liệu thống nhất.

---

## 1. Bức tranh tổng thể

**Nginx** đóng vai trò entry point duy nhất: terminate SSL/TLS, enforce Content-Security-Policy (CSP) và security headers (`infra/nginx/security-headers.conf`), định tuyến static assets của Angular SPA và proxy các request `/api/*`, SSE tới Spring Boot core.

<div align="center">
  <img src="./assets/Diagram.png" alt="System Architecture" width="100%"/>
  <p>
    <i>Hình 1: Luồng tương tác hệ thống từ Client qua Nginx đến Core Backend và Infrastructure</i>
  </p>
</div>

> [!TIP]
> **Vì sao chọn Modular Monolith?** Tránh độ trễ mạng và chi phí điều phối distributed transaction của microservices, đồng thời giữ ranh giới module sạch sẽ qua kiểm thử kiến trúc tự động (`ModularArchitectureTest`).

---

## 2. Tổ chức Backend (10 Maven Modules)

Backend được chia thành 10 Maven modules độc lập dưới namespace `com.dawn.*`. Giao tiếp liên module **chỉ** được phép đi qua `*ModuleApi` hoặc `dawn-common` (được enforce bởi 10 rule ArchUnit trong `ModularArchitectureTest`).

| Module | Domain & Trách nhiệm | Công nghệ chính |
| --- | --- | --- |
| `dawn-web` | Bootstrapper (`@SpringBootApplication`), REST Controllers, OpenAPI, ArchUnit tests | Spring Web, OpenAPI |
| `dawn-common` | Shared Kernel: exceptions, `ResponsePage`, `AuditLog`, `Outbox`, `AfterCommit`, `@DistributedIdempotent`, `ClockConfig`, `FileSignatureValidator` | Spring AOP, Redis, JPA |
| `dawn-identity` | Auth core: **RS256 JWKS** (`DatabaseJwkSource`, `/.well-known/jwks.json`), **TOTP MFA** (RFC 6238), Refresh Token rotation, `TokenRevocationService`, RBAC, dual Account+IP `LoginLockoutService` | Spring Security, Redis |
| `dawn-catalog` | Quản lý danh mục phim (+ TMDB Backend Proxy), bài viết (`Article`), và voucher (maker-checker, khung giờ `@ValidTimeWindow`) | Flyway, JPA |
| `dawn-cinema` | Hạ tầng rạp: cụm rạp (`Theater`), phòng chiếu (`Room`), sơ đồ ghế (`SeatTemplate`), lịch chiếu (`Showtime`) | Flyway, JPA |
| `dawn-booking` | **Logic Engine**: vòng đời đặt vé (`Reservation`), giữ ghế mềm (`SeatHoldService`), bán vé tại quầy (`CounterSaleService`), đối soát | Redis, RabbitMQ, Outbox |
| `dawn-payment` | Cổng thanh toán (**VNPay, MoMo, VietQR EMVCo + HMAC webhook, Mock**), callback verification, hoàn tiền 2 bước (`PaymentRefundSupport`) | Resilience4j, ZXing |
| `dawn-notification` | Thông báo realtime (SSE `SseService` + `SseHeartbeatJob` 20s, STOMP auth) và gửi email xác nhận | SSE, WebSocket, JavaMail |
| `dawn-reporting` | Thống kê dashboard (`ObjectProvider` cache-safe) và xuất báo cáo PDF/Excel | RabbitMQ, JasperReports |
| `dawn-ai` | Chatbot **Read-Only** (Redis `ChatMemoryStore`, `<untrusted_data>`, PII mask), dự báo & Classical ML (`CinemaAnomalyDetector`, `CustomerDemandClusterer`) | LangChain4j |

---

## 3. Đồng bộ Thời gian thực & Luồng Đặt vé 3 Pha

### 3.1. Realtime Seat Sync (Redis + SSE)
- **Soft Hold trên Redis**: Khi người dùng chọn ghế, hệ thống tạo khóa giữ ghế trên Redis với TTL 15 phút (chi tiết quy tắc ở `BR-01`, chuyển trạng thái ở [state-machine.md](./state-machine.md)).
- **SSE Heartbeat & Watchdog**: Mọi thay đổi trạng thái ghế (`HOLD` / `RELEASE` / `BOOKED`) được đẩy qua SSE (`/api/v1/notification/subscribe/showtime/**`). Backend gửi heartbeat mỗi **20 giây** (`SseHeartbeatJob`) và frontend có `ZombieSocketWatchdog` (**45 giây**) tự reconnect khi kết nối treo âm thầm.

### 3.2. Quy trình Đặt vé 3 Pha
1. **Pha 1 — Khởi tạo đơn (`INIT`)**: Tạo `Reservation` nháp với mã đơn (`reservationCode`) để theo dõi ý định giao dịch trước khi giữ ghế.
2. **Pha 2 — Giữ ghế mềm (`HOLD` trên Redis)**: Khóa ghế tạm thời trên Redis kèm `VelocityGuard`, chưa ghi cứng vé vào MySQL nhằm tránh rác dữ liệu khi giao dịch thất bại.
3. **Pha 3 — Thanh toán & Hoàn tất (`PAID` / `CONFIRMED`)**:
   - Tạo URL thanh toán qua `POST /api/v1/payment/create` được bảo vệ bởi `@DistributedIdempotent(failClosed = true)` (bất biến `I2` — trả `409 CONFLICT` nếu trùng, `503 SERVICE_UNAVAILABLE` nếu Redis lỗi).
   - Sau khi cổng thanh toán xác nhận thành công, hệ thống ghi bền vững xuống MySQL, xóa khóa giữ tạm trên Redis, ghi sự kiện vào bảng **Outbox** và kích hoạt xử lý bất đồng bộ qua **RabbitMQ** (xuất vé PDF, gửi email) sau khi transaction commit (`AfterCommit.run(...)`).

---

## 4. Frontend & Quản lý Trạng thái

Frontend xây dựng trên **Angular 20 (Zoneless Change Detection)**, tổ chức theo **Domain-Driven Design** (`core/`, `domain/`, `features/`, `shared/`):

- **State Management**: 100% sử dụng **`@ngrx/signals` (`signalStore`)** kết hợp `withCallState()` (`core/stores/call-state.feature.ts`). Toàn bộ 4 slice cũ (`Auth`, `Movie`, `Theater`, `Showtime`) đã migrate hoàn toàn khỏi NgRx Classic Store.
- **Resilience & UX**: Đồng bộ đồng hồ client-server qua `ServerClockService`, ngắt request nền im lặng bằng `HTTP_CONTEXT.silent()`, chống memory leak bằng `takeUntilDestroyed`.
- **Runtime Config**: Nạp URL API động lúc khởi động từ `/assets/config.js` (`loadRuntimeConfig()`) thay vì hardcode lúc build.

---

## 5. Hạ tầng & Observability

- **Containerization**: Orchestrate qua `infra/docker-compose.yml` (App, MySQL, Redis, RabbitMQ, Nginx) và `infra/docker-compose.monitor.yml`.
- **Database Migration**: Quản lý schema qua Flyway (`db/migration/`); dữ liệu seed demo tách riêng ở `db/seed/` và chỉ nạp với profile `local`.
- **Observability & SRE**: Prometheus (kèm alert rules tại `infra/prometheus/alerts.yml`), Grafana, Tempo (distributed tracing), Loki + Promtail (log aggregation).
- **Media CDN**: Poster phim và ảnh bài viết lưu trên Cloudinary; DB chỉ lưu URL sau khi kiểm tra magic-bytes qua `FileSignatureValidator`.
