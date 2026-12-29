# CinePlex — Bổ sung kết quả audit technical debt

> **[ARCHIVED — Snapshot 2026-12-28]** — Snapshot audit chỉ-đọc ngày 2026-12-28. Phần lớn các mục đã được xử lý ở các pha sau; giữ tại `docs/archive/` để tra cứu lịch sử. Các mục đã có trong [master-plan.md](../architecture/master-plan.md) được lược bỏ, trừ chi tiết mới có dẫn chứng riêng.

## P1

### Docs, API và cấu hình vận hành

- [endpoints.md](../api/endpoints.md) mô tả sai một số contract: Swagger UI dùng `/api/v1/swagger-ui.html`; route ghế dùng `/seats/showtimes/...` thay vì `/seats/showtime/...`; route phòng dùng `/rooms/theater/...` thay vì `/rooms/theaters/...`; voucher calculate ghi `POST` thay vì `GET`; endpoint confirm reservation được liệt kê nhưng không có trong controller. Tài liệu cũng thiếu hơn 30 route đang có trong controller.
- [setup.md](../operations/setup.md) hướng dẫn copy `.example.env` từ repo root, trong khi mẫu nằm ở [infra/.example.env](../../infra/.example.env); tên database mẫu và hướng dẫn runtime API cũng lệch với cấu hình đang dùng.
- Hướng dẫn dùng `APP_API_URL` và `/assets/config.js`, còn [entrypoint.sh](../../frontend/docker/entrypoint.sh) tạo `/assets/config.json` từ `API_URL`, được tải tại [runtime-config.ts](../../frontend/src/app/core/config/runtime-config.ts).
- [database-schema.md](../architecture/database-schema.md) và [state-machine.md](../architecture/state-machine.md) có mô tả trạng thái/migration không khớp schema và enum hiện tại; ví dụ `REFUNDED` được mô tả là đã loại bỏ nhưng vẫn tồn tại trong [ReservationStatus.java](../../backend/dawn-common/src/main/java/com/dawn/common/core/constant/ReservationStatus.java) và schema.
- [Collection.json](../postman/Collection.json) và [Environment.json](../postman/Environment.json) còn request sai method/path, biến môi trường và dữ liệu mẫu không khớp API hiện tại.

### Backend và reliability

- [VerificationMailListener.java](../../backend/dawn-notification/src/main/java/com/dawn/notification/service/VerificationMailListener.java) ghi địa chỉ email người nhận vào log; [EmailService.java](../../backend/dawn-notification/src/main/java/com/dawn/notification/service/EmailService.java) cũng ghi recipient ở nhiều luồng. Việc này trái bất biến I4 trong [INVARIANTS.md](../security/INVARIANTS.md).
- [dawn-common/pom.xml](../../backend/dawn-common/pom.xml) khai báo `spring-security-test` không có scope `test`; dependency test vì thế được truyền sang dependency graph production của module dùng `dawn-common`.
- [OutboxPublisher.java](../../backend/dawn-common/src/main/java/com/dawn/common/core/outbox/OutboxPublisher.java) đánh dấu event `SENT` ngay sau `convertAndSend`. [RabbitMQConfig.java](../../backend/dawn-common/src/main/java/com/dawn/common/infra/rabbitmq/RabbitMQConfig.java) không thiết lập publisher confirms tại bean; nếu không có cấu hình bên ngoài tương đương, broker chưa xác nhận vẫn có thể bị ghi nhận là gửi thành công.

## P2

- `PaymentStatus` của frontend không có `FAILED`, trong khi backend trả trạng thái đó từ endpoint danh sách payment lỗi. Contract nằm ở [enum.ts](../../frontend/src/app/core/constants/enum.ts), [PaymentRefundDTO.java](../../backend/dawn-payment/src/main/java/com/dawn/payment/dto/response/PaymentRefundDTO.java), [PaymentRefundSupport.java](../../backend/dawn-payment/src/main/java/com/dawn/payment/service/impl/PaymentRefundSupport.java) và [payment.service.ts](../../frontend/src/app/domain/payment/data-access/payment.service.ts). Frontend cũng thiếu `UNKNOWN` trong `PaymentMethod`, dù enum Java có giá trị này.
- [runtime-config.ts](../../frontend/src/app/core/config/runtime-config.ts) chờ request cấu hình mà không đặt timeout; [app.config.ts](../../frontend/src/app/app.config.ts) await hàm này trong app initializer, nên request bị treo có thể trì hoãn khởi động ứng dụng.
- Frontend lint ghi nhận 28 warnings và không có errors; ví dụ cỡ chữ nhỏ tại [info.component.html](../../frontend/src/app/features/client/profile/info/info.component.html) và native `<select>` tại [theater.component.html](../../frontend/src/app/features/client/home/components/theater-modal/theater.component.html).
- [playwright.config.ts](../../frontend/playwright.config.ts) yêu cầu Chrome cài sẵn; webServer chỉ khởi động Angular, trong khi [security.spec.ts](../../frontend/e2e/security.spec.ts) cần API tại cổng 8888. Điều kiện này chưa được thiết lập bởi cấu hình Playwright hiện tại.
- [docs/rules/workflow.md](../rules/workflow.md) và [docs/rules/testing.md](../rules/testing.md) đưa ví dụ PowerShell dùng `&&`, trái với quy tắc Windows PowerShell trong [master-plan.md](../architecture/master-plan.md).

## Phạm vi và giới hạn

- Audit chỉ-đọc; không thay đổi mã nguồn. Worktree đã có các thay đổi chưa commit trước khi audit bắt đầu.
- Frontend audit không ghi nhận thêm P0/P1; TypeScript và unit tests được báo cáo pass, lint có warnings như trên. Production build và E2E không chạy.
- Agent cross-layer không trả báo cáo. So sánh thủ công xác nhận mismatch enum thanh toán nêu trên; phần đối chiếu toàn bộ field DTO/schema/frontend chưa được xác nhận exhaustive.
