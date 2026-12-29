# Luật viết và giữ tài liệu (bắt buộc)

> Đọc trước khi tạo, sửa hoặc xóa bất kỳ file nào trong `docs/`.

## 1. Người đọc và loại tài liệu

Mỗi file chỉ phục vụ **một** người đọc và làm **một** việc.

| Loại | Người đọc | Trả lời | Ở đâu |
| --- | --- | --- | --- |
| Mục lục trung tâm | Cả hai | Tài liệu nào nằm ở đâu | `docs/INDEX.md` |
| Luật làm việc | AI & Developer | Làm thế nào cho đúng | `docs/AGENTS.md`, `docs/rules/*` |
| Nghiệp vụ | Chủ dự án, AI | Hệ thống **làm gì**, theo quy tắc nào | `docs/business/*` |
| Thiết kế giao diện | Frontend, Design | UI spec, design system, product principles | `docs/design/*` |
| Kiến trúc & Dữ liệu | AI, lập trình viên | Hệ thống **làm thế nào**, ADR, schema, state | `docs/architecture/*`, `docs/architecture/adr/*` |
| API & Kiểm thử | AI, Frontend, QA | Contract, endpoints, Postman, chiến lược test | `docs/api/*`, `docs/postman/*`, `docs/testing/*` |
| Vận hành & Cài đặt | DevOps, Developer | Setup, Docker, env, runbooks, scale | `docs/operations/*` |
| Bảo mật & SRE | Security, SRE, AI | Bất biến `I1`–`I4`, ma trận RBAC & PII | `docs/security/*` |
| Lưu trữ lịch sử | Tech Lead, AI | Kế hoạch/audit cũ đã hoàn tất | `docs/archive/*` |

- **Nghiệp vụ** viết bằng tiếng Việt thường: không code, không SQL, không tên class. Chủ dự án đọc xong phải hiểu hệ thống làm gì.
- **Kỹ thuật** được dùng code, bảng, sơ đồ. Quy tắc nghiệp vụ không giải thích lại ở đây, chỉ trỏ mã (`BR-xx`, `UC-xx`, `I1`–`I4`).
- Chủ dự án quyết **nghiệp vụ**. AI quyết cách làm kỹ thuật để thực hiện nghiệp vụ đó.

## 2. Năm luật giữ tài liệu không cũ

1. **Mỗi điều chỉ ghi ở một chỗ.** Chỗ khác cần thì trỏ tới (tên file + mã mục), không chép lại.
2. **Tài liệu tra cứu chỉ mô tả hiện trạng.** Không ghi "sẽ làm", "đề xuất", "đã hoàn thành 100%", "[cần xác nhận]".
3. **Sửa code thì sửa tài liệu trong cùng đợt.** Đổi API, state, rule bảo mật hay kiến trúc thì cập nhật `docs/` ngay trong cùng đợt thay đổi.
4. **Lý do quyết định ghi ngắn gọn có ngày**: "Quyết định X, vì Y, ngày Z". Quyết định bị thay thì giữ lại và ghi "đã thay bằng…", không xóa.
5. **Tài liệu khác code thì code là sự thật.** Sửa tài liệu cho khớp. Nếu code có vẻ sai về nghiệp vụ, hỏi chủ dự án.

## 3. Mã để nối nghiệp vụ và kỹ thuật

| Mã | Nghĩa | Ở đâu định nghĩa |
| --- | --- | --- |
| `UC-xx` | Một chức năng người dùng làm được | `docs/business/user-story.md` |
| `BR-xx` | Quy tắc nghiệp vụ bắt buộc | `docs/business/user-story.md` |
| `I1`–`I4` | Bất biến bảo mật & SRE | `docs/security/INVARIANTS.md` |

- Mã đã đặt thì **không đổi, không dùng lại** cho việc khác. Bỏ thì ghi "đã bỏ".

## 4. Cách viết một file nghiệp vụ

Mỗi file trong `docs/business/` có cùng cấu trúc:

1. **Mục tiêu** (1–2 câu).
2. Danh sách **chức năng (`UC-xx`)**: ai dùng, điều kiện trước, luồng chính, kết quả. Câu ngắn, gạch đầu dòng.
3. **Quy tắc nghiệp vụ (`BR-xx`)**: các ràng buộc bất biến của domain.
4. **Khác biệt với code**: chỗ nghiệp vụ ghi một đằng, code làm một nẻo, hoặc chưa làm.

Không viết: văn phong học thuật, đoạn lý thuyết, tên bảng/cột/class trong phần mô tả nghiệp vụ.

## 5. Khi sửa tài liệu

- Trước khi xóa hay chuyển nội dung: tìm các nơi trỏ tới nó và sửa theo.
- Sau khi sửa: mọi đường dẫn tương đối phải tồn tại. Cập nhật `docs/INDEX.md` nếu thêm, đổi tên hoặc xóa file.
- Khi commit riêng tài liệu, dùng prefix `docs(<vùng>): ...`.
