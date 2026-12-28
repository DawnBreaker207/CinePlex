# Luật Backend (`backend/`)

## 1. Ranh giới 10 Maven Modules
- Module giao tiếp với module khác **chỉ** thông qua interface `*ModuleApi` hoặc DTO/event trong `dawn-common`.
- `dawn-common` không được phụ thuộc vào bất kỳ module nghiệp vụ `dawn-*` nào khác.
- Mọi vi phạm cấu trúc tầng và phụ thuộc chéo bị chặn tự động bởi `ModularArchitectureTest`.

## 2. Phân tầng & Transaction
- **Controller**: Không `@Transactional`, không inject `*Repository`, không inject `*ServiceImpl` (chỉ inject interface `*Service`).
- **Service**: Dùng `@Transactional(readOnly = true)` cho các method đọc (`find*`, `get*`, `list*`). Không gọi external HTTP (VNPay, MoMo, Cloudinary, OpenRouter) bên trong `@Transactional`.
- **Side Effects**: Mọi thao tác bắn SSE, gửi mail, publish event hoặc sửa/xóa Redis sau khi ghi DB phải bọc trong `AfterCommit.run("...", () -> ...)`.
- **Thời gian**: Inject `Clock` bean thay vì gọi static `LocalDateTime.now()` / `Instant.now()`.

## 3. Database & Flyway
- `spring.jpa.open-in-view` luôn là `false`.
- Schema thay đổi qua `backend/dawn-web/src/main/resources/db/migration/schema/V<next>__<name>.sql`.
- `spring.flyway.validate-on-migrate` luôn là `true`. Dữ liệu demo đặt trong `db/seed/` và chỉ nạp ở profile `local`.
- Tránh thêm `@Data` lên JPA `@Entity` mới; ưu tiên `@Getter` / `@Setter` và `equals`/`hashCode` an toàn theo `id`.

## 4. Validation & Bounds
- Mọi API phân trang bị giới hạn bởi `spring.data.web.pageable.max-page-size: 100`.
- Dùng `@ValidTimeWindow` cho DTO có cặp thời gian bắt đầu/kết thúc (suất chiếu, voucher).
