# Security & Release Audit Checklist (`docs/security/audit-checklist.md`)

> Checklist tự rà bắt buộc trước khi merge vào `main` hoặc phát hành production, gắn trực tiếp với [INVARIANTS.md](./INVARIANTS.md) (`I1`–`I4`) và [rbac-pii-matrix.md](./rbac-pii-matrix.md).

## 1. RBAC & Bề mặt API (`I1`, `I4`)

- [ ] Mọi endpoint thay đổi trạng thái (`POST`/`PUT`/`PATCH`/`DELETE`) có `@PreAuthorize` rõ ràng qua hằng `AuthorizationExpressions.*` (0 chuỗi literal `hasAnyRole(...)` mới).
- [ ] `SecurityGapPentestTest` (`dawn-web`) PASS 100%.
- [ ] `ModularArchitectureTest` PASS 100% (không rò rỉ package `internal` giữa các module `dawn-*`).

## 2. Chống Race Condition, Giá & Thanh toán (`I1`, `I2`)

- [ ] Giữ ghế nguyên tử qua Redis Lua (`SeatHoldLuaRaceIT`: 30 luồng đồng thời chỉ **1** người thắng, `winners == 1`).
- [ ] Số tiền thanh toán lấy từ server-side `PaymentQuote`, không tin `amount` từ client.
- [ ] Webhook/callback thanh toán xác thực chữ ký HMAC và idempotent; endpoint tài chính dùng `@DistributedIdempotent(failClosed = true)`.
- [ ] `OutboxBatchProcessor` thực hiện Claim-then-Publish ngoài transaction MySQL; không ghim HikariCP pool qua RabbitMQ I/O.

## 3. Audit Ledger & Dữ liệu cá nhân (Nghị định 13/2023/NĐ-CP)

- [ ] Chuỗi hash SHA-256 trên `audit_log` toàn vẹn (`CryptographicAuditLedgerTest` PASS và `GET /api/v1/audit-logs/verify` hợp lệ).
- [ ] Xóa/ẩn danh tài khoản (`AccountPrivacyServiceImpl`) xóa PII trên `users` đồng thời phát `UserAnonymizedEvent` để `UserAnonymizedBookingListener` ẩn danh `reservation` và `combo_orders` lịch sử.
- [ ] Không log mật khẩu, JWT, secret, hay PII nhạy cảm ra console/audit log.

## 4. Supply Chain & Secret Hygiene

- [ ] Không commit `.env`, private key, hoặc credential thật vào Git (`git status` sạch, chỉ giữ `infra/.example.env`).
- [ ] Pipeline CI `.github/workflows/ci.yml` vượt qua Trivy scan (`CRITICAL` fail gate `exit-code: '1'`).
- [ ] Toàn bộ test BE (`.\mvnw.cmd test` + `-Pintegration`) và FE (`ng lint`, `ng build`, Karma) PASS 100%.
