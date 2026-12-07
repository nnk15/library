# Kế hoạch nâng cấp Library

**Mục tiêu** — Triển khai chín hạng mục người dùng yêu cầu theo ba nhóm, dùng Spring Boot, PostgreSQL/Flyway và Next.js hiện có.

**Phạm vi** — Tài khoản mới cần xác minh email. Tài khoản độc giả hiện có giữ quyền đăng nhập trong thời gian chuyển tiếp và được nhắc xác minh. Dùng `book_daily_views` từ migration V5 cho lượt đọc. Các thử nghiệm local dùng dữ liệu thử và dịch vụ giả lập khi cấu hình bên ngoài chưa có.

## Giao diện giữa các nhóm triển khai

| Hạng mục | Mã phụ trách | Kiểm thử cần có |
| --- | --- | --- |
| 1. Xác thực | `auth/`, `user/`, cấu hình bảo mật, biểu mẫu xác thực, V6 | Token dùng một lần và hết hạn, tài khoản cũ/mới, thu hồi phiên, kiểm tra danh tính Google |
| 2. Reader Pro | Trình đọc, API vị trí cuộn/ghi chú, trang ghi chú, V7 | Khôi phục phần trăm, kiểm tra trích dẫn và quyền sở hữu, lưu tùy chỉnh, chuyển chương |
| 3. Đánh giá và bình luận | Module phản hồi, component sách/chương, quản trị, V8 | Điểm 1–5, trả lời cùng chủ đề, báo cáo, ẩn bình luận |
| 4. Tủ sách và thống kê đọc | `reading/`, trang tủ sách và mục tiêu, V9 | Chuyển kệ, thống kê theo ngày, chuỗi ngày kể cả hôm nay chưa đọc, mục tiêu theo năm |
| 5. Khám phá và tìm kiếm | Catalog API, tìm kiếm, gợi ý sách, màn hình công khai | Gợi ý theo tên/tác giả, gợi ý cùng thể loại, phân trang và sắp xếp ổn định |
| 6. PWA và thẻ trích dẫn | Manifest, service worker, trình đọc | Đọc lại chương công khai khi offline, biệt lập dữ liệu tài khoản, xuất PNG |
| 7. Biểu đồ quản trị | API tổng hợp của Admin, màn hình tổng quan | Ngày/tuần và top sách/tác giả theo V5, lượng đăng ký mới và báo cáo |
| 8. Nhập sách | Admin import API và màn hình xem trước | Tách chương TXT, DOCX, EPUB theo thứ tự, xác nhận và giao dịch tạo/xuất bản |
| 9. Cache | Bộ nhớ đệm backend cho truy vấn công khai | Thời hạn, giới hạn bộ nhớ, trạng thái xuất bản, lỗi tải |

## Thứ tự và xác minh

- [ ] Chốt schema và API của xác thực, Reader Pro, phản hồi. Viết kiểm thử cho từng luồng mới trước mã triển khai.
- [ ] Nối tính năng đọc vào Tủ sách, thống kê, tìm kiếm, PWA và thẻ trích dẫn.
- [ ] Hoàn thành tổng hợp thống kê Admin, nhập sách và cache. Xác minh quyền trên từng tuyến thử.
- [ ] Chạy Maven, kiểm thử frontend, TypeScript và kiểm tra build. Đối chiếu các thử nghiệm thật cần cấu hình email/OAuth với kết quả local.

## Ca tập trung khi rà soát

- Không mất tủ sách/lịch sử khi tài khoản hiện có xác minh hoặc chủ động liên kết Google.
- Ghi chú, vị trí đọc và trạng thái kệ luôn gắn với người dùng đang đăng nhập.
- Nội dung bị ẩn và báo cáo được xử lý nhất quán ở các API, màn hình quản trị và cache.
- File nhập quá lớn, văn bản rỗng hoặc tài liệu nén lỗi được từ chối mà không tạo sách dở dang.
- Các đường dẫn công khai có phân trang ổn định và không lưu dữ liệu tài khoản vào cache offline.
