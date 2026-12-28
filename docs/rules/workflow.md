# Quy trình làm việc chuẩn (Workflow)

## 1. Cấu trúc repo
- `backend/`: Multi-module Maven (`dawn-common`, `dawn-identity`, `dawn-catalog`, `dawn-cinema`, `dawn-booking`, `dawn-payment`, `dawn-notification`, `dawn-reporting`, `dawn-ai`, `dawn-web`).
- `frontend/`: Angular 20 SPA + Playwright E2E (`frontend/e2e/`).
- `infra/`: Docker Compose (`docker-compose.yml`, `docker-compose.monitor.yml`) và Nginx.

## 2. Quy trình 5 bước cho một task
1. Đọc mục lục `docs/INDEX.md` và file luật tương ứng (`backend.md`, `frontend.md`, `testing.md`, `docs.md`, `INVARIANTS.md`).
2. Định vị đúng module/domain, đọc code hiện có trước khi sửa (tránh tạo trùng helper đã có như `AfterCommit`, `ClockConfig`, `ServerClockService`, `withCallState`).
3. Sửa code gọn, giữ đúng ranh giới module (`*ModuleApi`); nếu đổi API, kiến trúc hoặc quy tắc, cập nhật `docs/` trong cùng đợt.
4. Chạy test xác minh tương ứng trước khi báo xong.
5. Không tự ý commit hoặc reset thay đổi ngoài phạm vi task nếu user chưa yêu cầu.

## 3. Lệnh kiểm tra nhanh
- Backend unit + ArchUnit tests: `cd backend && .\mvnw.cmd test`
- Frontend lint, build, unit tests: `cd frontend && npm run lint && npm run build && npm test -- --watch=false`
