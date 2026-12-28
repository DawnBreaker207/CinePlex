# Đặc tả Nghiệp vụ CinePlex (`user-story.md`)

> Tuân thủ cấu trúc chuẩn theo [Luật viết tài liệu](../rules/docs.md) §4. Không dùng tên class, tên bảng hay SQL trong phần mô tả nghiệp vụ.

## 1. Mục tiêu

CinePlex cho phép khách xem thông tin phim và lịch chiếu, người dùng đặt vé trực tuyến theo sơ đồ ghế thời gian thực và thanh toán qua cổng điện tử, nhân viên rạp bán vé tại quầy và soát vé QR, còn quản trị viên điều hành danh mục phim, rạp, lịch chiếu, voucher, hoàn tiền và báo cáo doanh thu.

---

## 2. Danh sách chức năng (`UC-xx`)

### Khách vãng lai (Guest)
- **`UC-01` Xem danh sách phim**: Khách xem phim đang chiếu và sắp chiếu, lọc/tìm kiếm theo tên phim.
- **`UC-02` Xem chi tiết phim**: Khách xem mô tả, thời lượng, thể loại, trailer và đánh giá của phim.
- **`UC-03` Xem lịch chiếu theo rạp và ngày**: Khách chọn cụm rạp và ngày để xem danh sách suất chiếu kèm số ghế trống.

### Người dùng đã đăng nhập (User)
- **`UC-04` Đăng ký, xác thực email & đăng nhập**: Người dùng tạo tài khoản, xác thực qua email, đăng nhập và tự động làm mới phiên.
- **`UC-05` Xem sơ đồ ghế & giữ ghế thời gian thực**: Người dùng mở sơ đồ ghế của suất chiếu, chọn ghế đơn/đôi và thấy trạng thái ghế của người khác cập nhật tức thời.
- **`UC-06` Áp mã giảm giá (Voucher) & chọn combo**: Người dùng nhập mã voucher hợp lệ để tính lại tổng tiền trước khi thanh toán.
- **`UC-07` Thanh toán & nhận vé**: Người dùng thanh toán qua VNPay/MoMo/Mock; khi thành công hệ thống xác nhận đơn và gửi vé điện tử kèm mã vạch/QR.
- **`UC-08` Xem lịch sử đặt vé & hủy vé**: Người dùng xem các vé sắp tới/đã đặt và gửi yêu cầu hủy khi đủ điều kiện.

### Nhân viên quầy & Soát vé (Staff)
- **`UC-09` Bán vé tại quầy (Counter Sale)**: Nhân viên chọn suất chiếu, chọn ghế trực tiếp trên sơ đồ, thu tiền mặt/thẻ/chuyển khoản và xuất vé tức thì.
- **`UC-10` Soát vé vào rạp (Check-in)**: Nhân viên quét mã QR/mã vạch bằng camera hoặc nhập mã đơn để xác thực và check-in vé hợp lệ.

### Quản trị viên & Tài chính (Admin / Finance)
- **`UC-11` Quản lý phim & bài viết**: Quản trị viên thêm/sửa/xóa phim (hỗ trợ lấy metadata từ TMDB) và quản lý tin tức/khuyến mãi.
- **`UC-12` Quản lý cụm rạp, phòng chiếu & sơ đồ ghế**: Quản trị viên thiết lập rạp, phòng chiếu, thiết kế bố cục ghế (ghế thường, VIP, ghế đôi).
- **`UC-13` Quản lý suất chiếu & voucher**: Quản trị viên lập lịch chiếu theo phòng/giờ và tạo/duyệt voucher (quy trình 2 người: tạo và phê duyệt).
- **`UC-14` Xử lý hoàn tiền & xem báo cáo**: Bộ phận tài chính duyệt/từ chối yêu cầu hoàn tiền; quản trị viên xem dashboard doanh thu và xuất báo cáo.

---

## 3. Quy tắc nghiệp vụ cốt lõi (`BR-xx`)

- **`BR-01` Thời hạn giữ ghế mềm**: Ghế được giữ tạm tối đa **15 phút**; hết hạn chưa thanh toán thì ghế tự động giải phóng cho khách khác.
- **`BR-02` Chống đặt trùng & thanh toán trùng**: Một ghế trong cùng suất chiếu không thể bán cho hai đơn; mỗi yêu cầu tạo giao dịch thanh toán chỉ được xử lý một lần (chặn double-submit). Nếu hạ tầng khóa phân tán gặp sự cố, hệ thống từ chối tạo giao dịch thanh toán mới để tránh bán trùng.
- **`BR-03` Kiểm soát hoàn tiền 2 bước**: Đơn đã thanh toán khi hủy sẽ chuyển sang trạng thái chờ hoàn tiền và bắt buộc phải được tài khoản có quyền Tài chính phê duyệt hoặc từ chối.
- **`BR-04` Khóa tài khoản khi đăng nhập sai**: Nhập sai mật khẩu liên tiếp quá ngưỡng cho phép sẽ bị tạm khóa đăng nhập trong một khoảng thời gian.
- **`BR-05` Hiệu lực Voucher & Maker-Checker**: Voucher chỉ có hiệu lực trong khung thời gian hợp lệ (ngày bắt đầu không sau ngày kết thúc), còn lượt sử dụng, đạt giá trị đơn tối thiểu và phải qua bước duyệt trước khi kích hoạt.
- **`BR-06` Quyền sở hữu dữ liệu đặt vé**: Người dùng chỉ được xem, khôi phục hoặc hủy đơn đặt vé thuộc quyền sở hữu của chính mình (trừ quản trị viên).
- **`BR-07` Giới hạn truy vấn phân trang**: Mọi danh sách phân trang bị giới hạn tối đa **100 phần tử/trang**.
- **`BR-08` Kiểm tra tệp tải lên**: Ảnh poster/thumbnail tải lên phải là định dạng ảnh hợp lệ theo chữ ký nhị phân thực tế của tệp, không chỉ tin vào phần mở rộng tên tệp.

---

## 4. Khác biệt với code

- Hiện trạng các chức năng `UC-01`..`UC-14` và quy tắc `BR-01`..`BR-08` đều đã khớp với cài đặt thực tế sau Sprint 1–4.
- Lưu ý vận hành: `UC-10` (quét camera trực tiếp) phụ thuộc API `BarcodeDetector` của trình duyệt (hỗ trợ tốt trên Chrome/Edge); trên trình duyệt không hỗ trợ, nhân viên nhập mã đơn thủ công.
