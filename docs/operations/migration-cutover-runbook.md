# Runbook Migration & Cutover Zero-Downtime (`docs/operations/migration-cutover-runbook.md`)

> Quy trình chuẩn khi phát hành thay đổi schema Flyway (`V19+`) trên MySQL `8.4.5` cho hệ thống đa instance sau Nginx. Xem thêm thiết kế chi tiết tại [adr-001-db-scale-redesign-100m.md](../architecture/adr/adr-001-db-scale-redesign-100m.md).

## 1. Nguyên tắc bất biến

- **Không bao giờ sửa file migration đã áp dụng (`V1`–`V18`).** Mọi chỉnh sửa schema phải tạo file mới `V19__...sql` trở lên.
- **Expand-and-Contract bắt buộc cho cột/bảng có traffic:**
  1. **Expand:** thêm cột nullable / bảng mới / index `ALGORITHM=INPLACE, LOCK=NONE` (hoặc dual-write từ ứng dụng).
  2. **Backfill:** chạy batch nhỏ có giới hạn (`LIMIT 5000`, `SLEEP`) ngoài giờ cao điểm.
  3. **Switch Reads:** chuyển query sang cột mới sau khi đã backfill 100%.
  4. **Contract:** chỉ đặt `NOT NULL` / `DROP COLUMN` cũ ở bản phát hành sau khi toàn bộ replica đã chạy code mới.

## 2. Pre-flight Checklist (Trước khi chạy migration)

- [ ] Chụp snapshot / `mysqldump` theo [backup-restore-runbook.md](./backup-restore-runbook.md).
- [ ] Kiểm tra `flyway_schema_history` không có trạng thái `success = 0` (failed migration).
- [ ] Verify migration mới chạy sạch từ `V1` → `Vn` trên Testcontainers `mysql:8.4.5`:
  ```powershell
  Set-Location D:\Code\CinePlex\backend
  .\mvnw.cmd test-compile failsafe:integration-test failsafe:verify -Pintegration -pl dawn-web
  ```
- [ ] Kiểm tra `SchemaParityAndConstraintTest` pass 100% với entity JPA.

## 3. Cutover (Rolling Deploy)

1. Deploy phiên bản **Expand + Dual-write** lên từng instance backend sau Nginx (`upstream backend_pool`).
2. Theo dõi log Flyway xác nhận schema version mới đã `Successfully applied`.
3. Quan sát metric trong 15 phút đầu:
   - `cineplex.invariant.anomalies == 0`
   - `hikaricp.connections.pending == 0`
   - Tỉ lệ HTTP `5xx == 0%`

## 4. Rollback khi có sự cố

- **Nếu lỗi ở bước Expand (code mới chưa ghi cột cũ lệch):** hạ traffic về image cũ — do cột mới nullable nên code cũ vẫn chạy bình thường, **không** cần `DROP` khẩn cấp.
- **Nếu lỗi dữ liệu nghiêm trọng:** dừng ghi (maintenance mode Nginx), khôi phục từ snapshot/binlog theo [backup-restore-runbook.md](./backup-restore-runbook.md) và [incident-response-playbook.md](./incident-response-playbook.md).
