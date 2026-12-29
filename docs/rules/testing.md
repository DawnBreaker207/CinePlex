# Luật Testing (`backend/` & `frontend/`)

## 1. Backend
- **Unit tests**: Dùng `@ExtendWith(MockitoExtension.class)` + constructor injection; inject `Clock` cố định cho mọi test liên quan thời gian.
- **Architecture tests**: `ModularArchitectureTest` (`dawn-web`) phải luôn xanh — bảo vệ ranh giới module, cấm `@Transactional` ở Controller, cấm `@Autowired` field injection, ép `@Scheduled` đúng chỗ.
- **Chạy test mặc định**: `cd backend && .\mvnw.cmd test` (bỏ qua group `integration` nặng khi dev nhanh; chạy riêng integration test khi sửa luồng DB/Redis/RabbitMQ).

## 2. Frontend
- Unit test đặt cạnh file nguồn (`*.spec.ts`), chạy headless: `npm test -- --watch=false`.
- E2E Playwright nằm trong `frontend/e2e/` (`npx playwright test`).

## 3. Định nghĩa "Xong" cho một thay đổi
- Backend compile sạch và `.\mvnw.cmd test` pass 100%.
- Nếu chạm DB/Redis/Lua/retention/query nóng: chạy thêm `.\mvnw.cmd test -Pintegration -pl dawn-booking,dawn-web`.
- Nếu chạm Frontend: `npm run lint`, `npm run build`, và `npm test -- --watch=false` pass.
- Chiến lược đầy đủ & ma trận bất biến (I1–I4, nhóm A–F): xem [docs/testing/testing-strategy.md](../testing/testing-strategy.md).
