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
- **`UC-06` Áp mã giảm giá (Voucher)**: Người dùng nhập mã voucher hợp lệ để tính lại tổng tiền trước khi thanh toán. *(Ghi chú: tính năng chọn Combo bắp nước tạm ẩn khỏi luồng thanh toán trực tuyến cho đến khi hệ thống lưu trữ và tính tiền Combo ở máy chủ.)*
- **`UC-07` Thanh toán & nhận vé**: Người dùng thanh toán qua VNPay/MoMo/Mock; khi thành công hệ thống xác nhận đơn và gửi vé điện tử kèm mã vạch/QR.
- **`UC-08` Xem lịch sử đặt vé & hủy vé**: Người dùng xem các vé sắp tới/đã đặt và gửi yêu cầu hủy khi đủ điều kiện.

### Nhân viên quầy & Soát vé (Staff)
- **`UC-09` Bán vé tại quầy (Counter Sale)**: Nhân viên chọn suất chiếu, chọn ghế trực tiếp trên sơ đồ, thu tiền mặt/thẻ/chuyển khoản và xuất vé tức thì.
- **`UC-10` Soát vé vào rạp (Check-in)**: Nhân viên quét mã QR/mã vạch bằng camera hoặc nhập mã đơn để xác thực và check-in vé hợp lệ.

### Quản trị viên & Tài chính (Admin / Finance)
- **`UC-11` Quản lý phim & bài viết**: Quản trị viên thêm/sửa/xóa phim (hỗ trợ lấy metadata từ TMDB) và quản lý tin tức/khuyến mãi.
- **`UC-12` Quản lý cụm rạp, phòng chiếu & sơ đồ ghế**: Quản trị viên thiết lập rạp, phòng chiếu, thiết kế bố cục ghế (ghế thường, VIP, ghế đôi, ghế xe lăn).
- **`UC-13` Quản lý suất chiếu & voucher**: Quản trị viên lập lịch chiếu theo phòng/giờ và tạo/duyệt voucher (quy trình 2 người: tạo và phê duyệt).
- **`UC-14` Xử lý hoàn tiền & xem báo cáo**: Bộ phận tài chính duyệt/từ chối yêu cầu hoàn tiền; quản trị viên xem dashboard doanh thu và xuất báo cáo.

---

## 3. Quy tắc nghiệp vụ cốt lõi (`BR-xx`)

- **`BR-01` Thời hạn giữ ghế mềm**: Ghế được giữ tạm tối đa **15 phút**; hết hạn chưa thanh toán thì ghế tự động giải phóng cho khách khác. Khi áp dụng voucher trong thời gian giữ ghế, hạn giữ khóa ghế phải được đồng bộ với hạn đơn.
- **`BR-02` Chống đặt trùng & thanh toán trùng**: Một ghế trong cùng suất chiếu không thể bán cho hai đơn; mỗi yêu cầu tạo giao dịch thanh toán chỉ được xử lý một lần (chặn double-submit). Nếu hạ tầng khóa phân tán gặp sự cố, hệ thống từ chối tạo giao dịch thanh toán mới để tránh bán trùng.
- **`BR-03` Kiểm soát hoàn tiền 2 bước**: Đơn đã thanh toán khi hủy sẽ chuyển sang trạng thái chờ hoàn tiền và bắt buộc phải được tài khoản có quyền Tài chính phê duyệt hoặc từ chối.
- **`BR-04` Khóa tài khoản khi đăng nhập sai**: Nhập sai mật khẩu liên tiếp quá ngưỡng cho phép sẽ bị tạm khóa đăng nhập trong một khoảng thời gian.
- **`BR-05` Hiệu lực Voucher & Maker-Checker**: Voucher chỉ có hiệu lực trong khung thời gian hợp lệ (ngày bắt đầu không sau ngày kết thúc), còn lượt sử dụng, đạt giá trị đơn tối thiểu và phải qua bước duyệt trước khi kích hoạt.
- **`BR-06` Quyền sở hữu dữ liệu đặt vé**: Người dùng chỉ được xem, khôi phục hoặc hủy đơn đặt vé thuộc quyền sở hữu của chính mình (trừ quản trị viên).
- **`BR-07` Giới hạn truy vấn phân trang**: Mọi danh sách phân trang bị giới hạn tối đa **100 phần tử/trang**.
- **`BR-08` Kiểm tra tệp tải lên**: Ảnh poster/thumbnail tải lên phải là định dạng ảnh hợp lệ theo chữ ký nhị phân thực tế của tệp, không chỉ tin vào phần mở rộng tên tệp.
- **`BR-09` Ngưỡng cắt đặt vé trực tuyến & hiển thị lịch chiếu**: Đặt vé trực tuyến đóng **15 phút trước giờ chiếu**. Toàn bộ kênh khách hàng phải ẩn các suất đã quá ngưỡng cắt hoặc đã hủy; suất sắp chiếu nhưng hết ghế được hiển thị mờ với nhãn hết ghế. Phim được xếp vào nhóm đang chiếu nếu đã đến ngày phát hành và còn ít nhất một suất sắp chiếu; nếu hôm nay đã hết suất, màn hình lịch chiếu tự động chọn ngày gần nhất còn suất. Riêng màn hình quản trị vẫn xem được đầy đủ các suất đã qua để tra cứu.
- **`BR-10` Quy tắc bán vé tại quầy & soát vé**: Cửa sổ soát vé vào rạp mở từ **30 phút trước giờ chiếu** đến **20 phút sau giờ chiếu**. Bán vé tại quầy được phép thực hiện đến tối đa **20 phút sau giờ chiếu** nhưng bắt buộc từ chối nếu suất đã hủy hoặc ghế đang có khách trực tuyến giữ tạm. Mọi giao dịch bán tại quầy phải ghi nhận thanh toán tương ứng để doanh thu báo cáo khớp với số vé bán ra.
- **`BR-11` Chính sách xóa mềm bảo toàn lịch sử**: Phim, cụm rạp, phòng chiếu, ghế mẫu và bài viết khi xóa chỉ chuyển sang trạng thái ngừng hoạt động; suất chiếu dùng trạng thái đã hủy; voucher dùng trạng thái lưu trữ. Không xóa cứng làm mất lịch sử vé và giao dịch.
- **`BR-12` Đồng bộ giá hiển thị và giá thanh toán**: Giá hiển thị cho khách ở mọi bước đặt vé phải tính đúng theo từng loại ghế (thường, VIP, ghế đôi), trừ đúng mức giảm voucher đã áp dụng và khớp hoàn toàn với số tiền gửi sang cổng thanh toán.

---

## 4. Khác biệt với code

Các điểm lệch sau đã được ghi nhận qua kiểm toán và đang được chuẩn hóa theo lộ trình đồng bộ domain:
- Một số màn hình đặt vé vẫn hiển thị bước Combo cộng tiền ở giao diện nhưng máy chủ chưa lưu/tính tiền Combo (vi phạm `BR-12` → tạm ẩn Combo theo `UC-06`).
- Bán vé tại quầy chưa tạo bản ghi thanh toán tương ứng (lệch doanh thu báo cáo) và chưa kiểm tra khóa giữ ghế của khách trực tuyến (`BR-10`).
- Truy vấn lịch chiếu mặc định còn trả cả suất đã hủy hoặc quá giờ cắt (`BR-09`), sắp xếp giảm dần theo ngày làm trôi lịch hôm nay, và một số luồng xóa phim/rạp/bài viết vẫn gọi xóa cứng (`BR-11`).
- Một số enum và tên trường giữa máy chủ và giao diện (vai trò nhân viên/quản lý, ghế xe lăn, trạng thái thanh toán thất bại, mã đơn đặt vé ở lịch sử) đang lệch nhau và sẽ được đồng bộ theo [database-schema.md](../database-schema.md) và [endpoints.md](../api/endpoints.md).
- Lưu ý vận hành: `UC-10` (quét camera trực tiếp) phụ thuộc API `BarcodeDetector` của trình duyệt (hỗ trợ tốt trên Chrome/Edge); trên trình duyệt không hỗ trợ, nhân viên nhập mã đơn thủ công.

---

## 5. Lộ trình tính năng còn thiếu (Backlog đối chiếu — chưa triển khai)

> **Trạng thái:** Ghi nhận ngày 2026-12-29 sau khi đối chiếu với hai dự án tham chiếu cùng nghiệp vụ rạp chiếu phim. Toàn bộ mã `BL-xx` dưới đây là **backlog hậu nhánh hiện tại**, không làm thay đổi trạng thái đã hoàn thành của `UC-01`..`UC-14`. Đặc tả kỹ thuật và đối chiếu chi tiết nằm tại [campaign-and-dynamic-pricing-plan.md](../architecture/campaign-and-dynamic-pricing-plan.md) §6.

### Nhóm A — Có trong dự án tham chiếu, CinePlex còn thiếu
- **`BL-01` Combo bắp nước trọn vòng (P1)**: Mở lại bước chọn combo trong luồng đặt vé trực tuyến (`BR-12`), bổ sung màn hình quản trị danh mục combo, bán combo trực tiếp tại quầy và hàng đợi phát bắp/nước có đánh dấu đã giao. *(Hiện máy chủ đã có phần chọn combo theo đơn, chưa có quản trị, quầy bán và giao diện khách hàng.)*
- **`BL-02` Xác nhận giao vé giấy & tra cứu nhanh tại quầy (P1)**: Ghi nhận thời điểm nhân viên đã phát vé giấy tại quầy (tách bạch với soát vé vào phòng), tra cứu toàn bộ đơn từ mã vé lẻ, và xem báo cáo nhanh doanh thu quầy trong ngày.
- **`BL-03` Chiến dịch khuyến mãi theo dịp lễ (P2)**: Gom mã giảm giá, combo mùa vụ và bài viết khuyến mãi vào một chiến dịch có khung giờ áp dụng chung toàn rạp và giới hạn lượt dùng theo từng tài khoản để tránh ôm mã.
- **`BL-04` Quy tắc giá vé linh hoạt theo thời điểm (P2)**: Cấu hình giá cơ bản theo loại ghế toàn hệ thống kèm quy tắc cộng/trừ theo thứ trong tuần, khung giờ hoặc ngày lễ cụ thể, có xem trước bảng giá trước khi áp dụng thay vì sửa giá thủ công từng suất chiếu.
- **`BL-05` Đổi mật khẩu trực tiếp & lịch sử giao dịch khách hàng (P2)**: Cho phép người dùng đang đăng nhập tự đổi mật khẩu (ngoài luồng quên mật khẩu) và xem lịch sử các lần thanh toán của bản thân.
- **`BL-06` Tuân thủ bảo vệ dữ liệu cá nhân & tùy chọn thông báo (P2)**: Lưu xác nhận đồng ý điều khoản theo từng phiên bản, cho phép khách tự xóa tài khoản theo hình thức ẩn danh hóa (vẫn giữ hóa đơn/vé cho kế toán), và tự bật/tắt thông báo không bắt buộc theo kênh.
- **`BL-07` Công cụ dựng phòng chiếu & biên tập sơ đồ ghế nâng cao (P3)**: Tạo phòng nhanh từ mẫu có sẵn, nhân bản phòng chiếu, thêm/xóa nhanh cả hàng hoặc cột ghế, gộp ghế đơn thành ghế đôi và tách ngược ghế đôi về ghế đơn ngay trên giao diện quản trị.

### Nhóm B — Ý tưởng mở rộng tham khảo (chưa chốt làm ngay)
Các mục sau chỉ xuất hiện trong tài liệu ý tưởng mở rộng của dự án tham chiếu, gắn nhãn backlog dài hạn để theo dõi:
- **`BL-08` Tích điểm & đổi thưởng (Loyalty)**: Tích điểm theo giá trị thực trả trên cả kênh trực tuyến lẫn tại quầy, đổi quà nhận tại rạp hoặc tự động tặng mã giảm giá theo mốc vé.
- **`BL-09` Gói hội viên trả phí**: Mua và gia hạn gói theo kỳ hạn cố định để hưởng ưu đãi giá vé theo hạng thành viên.
- **`BL-10` Hàng đợi ảo cho suất chiếu nóng**: Điều tiết lượt truy cập theo lô trước bước giữ ghế khi mở bán phim bom tấn để tránh quá tải.
- **`BL-11` Danh sách chờ khi hết ghế (Waitlist)**: Cho phép khách đăng ký chờ và ưu tiên theo thứ tự khi có ghế được giải phóng do đơn giữ tạm hết hạn.
- **`BL-12` Gợi ý cụm ghế liền kề & cảnh báo ghế lẻ**: Tự động đề xuất nhóm ghế đẹp còn trống và cảnh báo nhẹ nếu khách chọn để sót một ghế đơn lẻ khó bán.
- **`BL-13` Sổ cái dòng tiền thống nhất**: Gộp mọi nguồn thu/chi (vé, combo, hoàn tiền, hội viên, đổi thưởng) vào một sổ chung khi hệ thống có thêm nhiều nguồn tiền mới.
- **`BL-14` Hóa đơn điện tử VAT**: Xuất, lưu trữ và cho khách tự tải hóa đơn điện tử khi thanh toán thành công, kèm hóa đơn điều chỉnh khi hoàn tiền.

### Nhóm C — Thế mạnh CinePlex đã có sẵn (giữ bối cảnh bàn giao)
Khi triển khai các mục `BL-xx` trên, cần giữ nguyên các năng lực đã hoàn thiện của CinePlex: bảo mật đăng nhập nâng cao (xác thực đa yếu tố, khóa kép theo tài khoản và địa chỉ mạng), thanh toán trực tuyến thực tế (VNPay, MoMo, VietQR), quy trình duyệt hoàn tiền 2 bước, trợ lý AI chỉ đọc kèm cảnh báo bất thường, và quản lý nhiều cụm rạp/phòng chiếu.
