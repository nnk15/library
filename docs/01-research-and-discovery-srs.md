# TÀI LIỆU ĐẶC TẢ YÊU CẦU (SRS) — BƯỚC 1: NGHIÊN CỨU VÀ XÁC ĐỊNH YÊU CẦU
**Dự án:** Website Thư viện & Đọc sách trực tuyến (`library`)  
**Giai đoạn:** 01 / 12 — Research & Discovery  
**Phiên bản:** 1.2 (Final — Phi thương mại / Phục vụ học tập & Portfolio)  
**Trạng thái:** Đã hoàn thiện, rà soát và khóa phạm vi Bước 1  
**Ngày cập nhật:** 2026-12-01  

---

## Tổng quan tài liệu
Tài liệu đặc tả yêu cầu nghiệp vụ (BRD/SRS), phân quyền, quy tắc nghiệp vụ, phạm vi MVP và tiêu chí nghiệm thu cho dự án **học tập & portfolio phi thương mại** — xây dựng website thư viện đọc sách, truyện văn học trực tuyến theo trọn quy trình 12 bước. Mọi hạng mục mang tính thương mại (mô hình doanh thu, quảng cáo, thanh toán, gói trả phí, vận hành doanh nghiệp) được lược bỏ hoàn toàn để tập trung tối đa vào **chất lượng kỹ thuật, kiến trúc, UX/UI, bảo mật và kiểm thử**.

---

## 1. Mục đích và mục tiêu dự án

### 1.1. Mục đích chính
- Xây dựng một website thư viện đọc sách/truyện trực tuyến hoàn chỉnh từ đầu đến cuối để **học tập, rèn luyện quy trình phát triển phần mềm thực tế và làm sản phẩm Portfolio**.
- Cho phép khách truy cập khám phá và đọc miễn phí **100% chương đã công bố** mà không bị ép đăng ký. Độc giả đã đăng ký có thể lưu tủ sách, tự động nhớ chương đang đọc dở giữa các thiết bị. Quản trị viên quản lý tập trung kho nội dung và tài khoản độc giả.

### 1.2. Mục tiêu cụ thể
- Tổ chức kho tác phẩm văn học (tiểu thuyết, truyện ngắn/dài/cổ tích/truyền thuyết/ngụ ngôn, ký sự, bút ký, tự truyện, tiểu sử, tản văn, chính luận & tiểu luận) theo thể loại, ngôn ngữ (`vi`/`en`), tác giả và chương.
- Thực hành thiết kế giao diện đọc chữ dài sạch sẽ, tối ưu Mobile-First và khả năng tiếp cận (WCAG 2.2 AA).
- Thực hành đầy đủ các kỹ năng cốt lõi: phân tích nghiệp vụ, phân quyền RBAC phía server, bảo mật web (chống XSS, SQLi, SSRF, kiểm tra file upload, quản lý phiên), thiết kế DB quan hệ, kiểm thử và triển khai thực tế.

---

## 2. Đối tượng người dùng mục tiêu (Target Audience)

| Tiêu chí | Xác định cho dự án |
|---|---|
| **Đối tượng** | Người đọc sách/truyện văn học trực tuyến (và người đánh giá sản phẩm Portfolio/học tập). |
| **Ngôn ngữ** | **Nội dung sách:** Hỗ trợ song ngữ **Tiếng Việt (`vi`)** và **Tiếng Anh (`en`)**.<br>**Giao diện (UI) MVP:** Tiếng Việt (cấu trúc code sạch để mở rộng i18n ở Phase 2 nếu cần). |
| **Thiết bị** | Ưu tiên Mobile (màn hình đọc trên điện thoại), đồng thời sử dụng tốt trên Tablet và Desktop. |
| **Hành vi & nhu cầu** | Tìm sách nhanh theo tên/tác giả, lọc theo thể loại, đọc mượt nhiều chương liên tiếp, không mất dấu chương đang đọc và tùy chỉnh cỡ chữ/chế độ sáng–tối dễ chịu cho mắt. |

---

## 3. Vai trò người dùng (User Roles) & Phạm vi theo giai đoạn

Hệ thống gồm **3 vai trò**: `Guest`, `Registered Reader` và `Admin`.

### 3.1. Khách vãng lai (Guest)
**Mục tiêu:** Khám phá kho sách nhanh chóng và đọc toàn bộ nội dung công khai không cần đăng nhập.

| Chức năng | Phạm vi |
|---|---|
| Xem trang chủ: sách nổi bật, sách mới cập nhật (phân trang) | **MVP** |
| Tìm kiếm theo tên sách, tác giả; lọc theo thể loại (hỗ trợ kết hợp đồng thời) | **MVP** |
| Xem chi tiết sách: ảnh bìa, tên, tác giả, ngôn ngữ, mô tả, thể loại, tiến độ nội dung, mục lục chương | **MVP** |
| Đọc **100% chương đã công bố**; chuyển Chương trước / Chương sau; chọn nhanh chương | **MVP** |
| Tùy chỉnh cỡ chữ và chế độ Sáng/Tối (lưu trên `localStorage`) | **MVP** |
| Đăng ký tài khoản độc giả, Đăng nhập | **MVP** |
| Bảng xếp hạng, lọc nâng cao trạng thái/ngôn ngữ, xem đánh giá & bình luận | Sau MVP (Phase 2) |

### 3.2. Độc giả đã đăng ký (Registered Reader)
**Mục tiêu:** Cá nhân hóa trải nghiệm đọc, lưu tủ sách và khôi phục đúng chương truy cập gần nhất. Bao gồm toàn bộ quyền đọc công khai của Guest và bổ sung:

| Chức năng | Phạm vi |
|---|---|
| Đăng xuất tài khoản | **MVP** |
| Lưu sách (Bookmark) và bỏ lưu sách khỏi tủ cá nhân | **MVP** |
| Tự động lưu chương truy cập gần nhất của từng cuốn sách và nút "Đọc tiếp" | **MVP** |
| Xem danh sách lịch sử đọc và xóa lịch sử đọc cá nhân | **MVP** |
| Xem/chỉnh sửa tên hiển thị (hồ sơ cơ bản) và đổi mật khẩu | **MVP** |
| Khôi phục mật khẩu qua email (Forgot Password) | Sau MVP (Phase 2)* |
| Lưu vị trí đoạn văn, đồng bộ cỡ chữ/theme vào tài khoản | Sau MVP (Phase 2) |
| Bình luận, đánh giá sao (Rating), báo cáo lỗi chương, thông báo chương mới | Sau MVP (Phase 2) |

*\* Ghi chú phát hành (Mục đích học tập/Portfolio): MVP chưa triển khai Forgot Password qua email để tránh cấu hình SMTP. Màn hình đăng nhập sẽ hiển thị ghi chú rõ ràng cho người dùng thử nghiệm; nếu sau này mở công khai đại trà cho người dùng thật lâu dài, bắt buộc bổ sung khôi phục mật khẩu an toàn trước khi mở rộng.*

### 3.3. Quản trị viên (Admin)
**Mục tiêu:** Quản lý tập trung kho sách, chương, thể loại, trạng thái xuất bản và tài khoản độc giả. Tài khoản Admin khởi tạo riêng qua cơ chế an toàn (seed/CLI, không hard-code mật khẩu mặc định trong mã nguồn), không cho phép tự đăng ký công khai quyền Admin.

| Nhóm | Chức năng | Phạm vi |
|---|---|---|
| **Xác thực** | Đăng nhập, đăng xuất trang quản trị; kiểm tra phân quyền server-side | **MVP** |
| **Dashboard** | Thống kê cơ bản: tổng số sách (theo trạng thái), tổng số chương, tổng số độc giả | **MVP** |
| **Thể loại** | Thêm, xem, sửa, xóa thể loại (Categories) | **MVP** |
| **Sách** | CRUD sách: tên sách, `author_name`, ngôn ngữ (`vi`/`en`), mô tả, ảnh bìa (Upload chính + URL phụ), thể loại, tiến độ nội dung (`Đang ra`/`Hoàn thành`/`Tạm ngừng`), cờ nổi bật (`is_featured`), trạng thái xuất bản (`Nháp`/`Đã công bố`/`Đã ẩn`) | **MVP** |
| **Chương** | CRUD chương theo sách: số thứ tự, tiêu đề, nội dung Plain text, sắp xếp thứ tự, trạng thái xuất bản (`Nháp`/`Đã công bố`/`Đã ẩn`) | **MVP** |
| **Người dùng** | Xem/tìm danh sách độc giả; khóa/mở khóa tài khoản độc giả | **MVP** |
| **Hồ sơ** | Xem thông tin cá nhân và đổi mật khẩu quản trị | **MVP** |
| **Mở rộng** | Module Tác giả riêng (Author CRUD), Tags, kiểm duyệt bình luận, xử lý báo cáo lỗi, thống kê lượt xem | Sau MVP (Phase 2) |

### 3.4. Nguyên tắc phân vai
- Không đồng nhất Admin với Backend: Admin sử dụng Frontend Admin; Backend xử lý nghiệp vụ, xác thực và phân quyền dùng chung cho tất cả vai trò.
- Tài khoản Admin mặc định tách khỏi tủ sách và lịch sử độc giả (tách biệt trách nhiệm — Separation of Duties).

---

## 4. Ma trận phân quyền (Permission Matrix — MVP)

Ký hiệu: **Có** = được phép; **Không** = từ chối; **Cá nhân** = chỉ dữ liệu của chính tài khoản đang đăng nhập.

| Hành động | Guest | Reader | Admin |
|---|---|---|---|
| Xem trang chủ, tìm kiếm, lọc theo thể loại | Có | Có | Có |
| Xem chi tiết sách & đọc 100% chương đã công bố | Có | Có | Có |
| Tùy chỉnh cỡ chữ, chế độ Sáng/Tối (`localStorage`) | Có | Có | Có |
| Đăng ký tài khoản độc giả | Có | Không | Không |
| Đăng nhập | Có | Có* | Có* |
| Đăng xuất | Không | Cá nhân | Cá nhân |
| Xem/sửa tên hiển thị, đổi mật khẩu | Không | Cá nhân | Cá nhân |
| Lưu / bỏ lưu sách vào tủ cá nhân | Không | Cá nhân | Không |
| Xem / xóa lịch sử đọc, đọc tiếp chương gần nhất | Không | Cá nhân | Không |
| Truy cập Admin Panel & xem Dashboard tổng quan | Không | Không | Có |
| Quản lý Thể loại (CRUD) | Không | Không | CRUD |
| Quản lý Sách (CRUD, ảnh bìa, nổi bật, xuất bản) | Không | Không | CRUD |
| Quản lý Chương (CRUD, thứ tự, xuất bản) | Không | Không | CRUD |
| Xem danh sách & Khóa/mở khóa tài khoản độc giả | Không | Không | Có |

*\* Đăng nhập áp dụng khi chưa có phiên xác thực hợp lệ.*

**Nguyên tắc bảo mật quyền truy cập:**
Backend bắt buộc xác thực danh tính, kiểm tra vai trò (RBAC), kiểm tra trạng thái tài khoản đang hoạt động (`active`) và quyền sở hữu tài nguyên trên **mọi yêu cầu được bảo vệ**.

---

## 5. Yêu cầu chức năng theo Module (Functional Requirements — MVP)

| Mã / Module | Vai trò | Mô tả yêu cầu chức năng |
|---|---|---|
| **FR-01 • Khám phá, Tìm kiếm & Phân trang** | Guest, Reader, Admin | Trang chủ hiển thị sách nổi bật và sách mới cập nhật (`latest_chapter_at` giảm dần, kèm thứ tự phụ ổn định theo ID/created_at). Tìm kiếm theo tên sách hoặc tác giả (không phân biệt hoa/thường; khuyến khích hỗ trợ tiếng Việt có dấu/không dấu), cho phép **kết hợp đồng thời** tìm kiếm + lọc theo Thể loại; từ khóa rỗng trả danh sách mặc định; không có kết quả hiển thị Empty State. Trang chi tiết hiển thị đầy đủ thông tin sách và mục lục chương theo thứ tự tăng dần. Phân trang đề xuất: **12 hoặc 20 sách/trang** và **50 chương/trang** (chốt cụ thể theo bố cục ở Bước 3–4). |
| **FR-02 • Đọc sách & Tùy chỉnh** | Guest, Reader, Admin | Đọc nội dung chương đã công bố (Plain text phân đoạn sạch sẽ). Nút Chương trước / Chương sau và bộ chọn nhanh chương. Đổi cỡ chữ và chế độ Sáng/Tối lưu trên `localStorage`. |
| **FR-03 • Xác thực & Tài khoản** | Guest, Reader, Admin | Đăng ký độc giả (email duy nhất, mật khẩu ≥ 8 ký tự, cho phép mật khẩu dài tới 128 ký tự, chặn mật khẩu quá yếu phổ biến), Đăng nhập, Đăng xuất (hủy phiên), Xem/sửa tên hiển thị, Đổi mật khẩu (yêu cầu mật khẩu hiện tại và thu hồi các phiên cũ). Admin không tự đăng ký công khai. |
| **FR-04 • Tủ sách cá nhân** | Reader | Thêm sách vào tủ (Bookmark), xem danh sách sách đã lưu (phân trang), bỏ lưu sách. Ngăn lưu trùng; tách biệt theo từng tài khoản. |
| **FR-05 • Lịch sử & Tiến độ đọc** | Reader | Tự động cập nhật chương truy cập gần nhất của từng cuốn sách khi Reader đọc chương công khai; cung cấp danh sách & nút "Đọc tiếp"; cho phép xem và xóa lịch sử đọc cá nhân. Xử lý an toàn khi chương/sách đã lưu bị ẩn hoặc xóa (`BR-22`). |
| **FR-06 • Quản trị Sách** | Admin | Xem danh sách (tìm kiếm/lọc), tạo, sửa, ẩn/xóa sách: tên sách, `author_name`, ngôn ngữ (`vi`/`en`), mô tả, ảnh bìa, một hoặc nhiều thể loại, tiến độ nội dung (`Đang ra`/`Hoàn thành`/`Tạm ngừng`), cờ nổi bật (`is_featured`), trạng thái xuất bản. |
| **FR-07 • Quản trị Chương** | Admin | Tạo, xem, sửa, xóa chương thuộc một cuốn sách: số thứ tự chương, tiêu đề, nội dung Plain text, trạng thái xuất bản. Hỗ trợ sắp xếp thứ tự và chặn trùng số thứ tự trong cùng cuốn sách. |
| **FR-08 • Quản trị Thể loại** | Admin | CRUD Thể loại (tên, slug, mô tả ngắn). Seed sẵn bộ thể loại văn học mục tiêu (Tiểu thuyết, Truyện ngắn, Truyện dài, Cổ tích, Truyền thuyết, Ngụ ngôn, Ký sự, Bút ký, Tự truyện, Tiểu sử, Tản văn, Chính luận & Tiểu luận). |
| **FR-09 • Quản trị Người dùng** | Admin | Xem danh sách, tìm kiếm tài khoản độc giả; khóa/mở khóa tài khoản độc giả. Không cho phép Admin tự khóa chính mình. |
| **FR-10 • Quản lý Xuất bản** | Admin | Chuyển đổi trạng thái `Nháp (Draft)` / `Đã công bố (Published)` / `Đã ẩn (Hidden)` cho Sách và Chương tuân theo ma trận xuất bản `BR-23`. |
| **FR-11 • Quản lý Ảnh bìa** | Admin | Hỗ trợ **Upload file ảnh làm phương án chính** (JPG/PNG/WebP ≤ 2MB; kiểm tra **magic bytes / nội dung thật của file**, giới hạn kích thước ảnh, sinh tên file ngẫu nhiên tránh ghi đè, dọn ảnh cũ khi thay) **kết hợp** tùy chọn **dán URL `https://` phụ** (hiển thị trực tiếp phía client, **server không tự tải ảnh từ URL ngoài để tránh SSRF**). Có `alt` phù hợp và ảnh fallback mặc định khi thiếu hoặc URL lỗi. |
| **FR-12 • Dashboard Quản trị** | Admin | Hiển thị thống kê nhanh: tổng số sách (theo trạng thái xuất bản), tổng số chương, tổng số độc giả. |
| **FR-13 • Hỗ trợ Hệ thống & Thông tin dự án** | Tất cả | Trang lỗi 404/500 thân thiện, trạng thái loading và empty state rõ ràng, hộp thoại xác nhận cho thao tác xóa/khóa. Trang thông tin cơ bản: Giới thiệu dự án, Điều khoản sử dụng mẫu & Chính sách quyền riêng tư/nguồn nội dung (phù hợp quy mô học tập). |

---

## 6. Yêu cầu phi chức năng (Non-Functional Requirements — NFR)

| Mã | Nhóm | Yêu cầu cụ thể cho MVP |
|---|---|---|
| **NFR-01** | Hiệu năng | Tải trang danh sách và chuyển chương nhanh; phân trang sách và mục lục; tối ưu ảnh & truy vấn DB.<br>• **Đo phòng thí nghiệm (Lighthouse):** `LCP ≤ 2,5s`, `CLS ≤ 0,1`, theo dõi `TBT` ở mức tốt.<br>• **Mục tiêu tương tác thực tế (Web Vitals tham khảo):** `INP ≤ 200ms` (không dùng TBT thay cho giá trị INP). |
| **NFR-02** | Responsive | Tương thích tốt từ màn hình Mobile nhỏ (360px) đến Tablet và Desktop; trang đọc tối ưu độ dài dòng chữ (60–75 ký tự/dòng) và giãn dòng dễ đọc. |
| **NFR-03** | Bảo mật | HTTPS khi deploy; băm mật khẩu (bcrypt/argon2); mật khẩu ≥ 8 ký tự (hỗ trợ đến 128 ký tự, chặn mật khẩu phổ biến dễ đoán); phiên có thời hạn & thu hồi phiên khi đăng xuất / đổi mật khẩu / khóa tài khoản; cookie `HttpOnly, Secure, SameSite` và chống CSRF (nếu dùng cookie); rate limiting đăng nhập; truy vấn tham số hóa/ORM chống SQLi; **escape hoàn toàn Plain text chống XSS**; kiểm tra magic bytes file upload & không fetch URL ngoài (chống SSRF); không commit secrets/mật khẩu Admin mặc định vào Git. |
| **NFR-04** | Usability | Luồng đọc tối giản (2–3 thao tác từ Trang chủ đến nội dung chương); phản hồi lỗi/thành công rõ ràng bằng tiếng Việt. |
| **NFR-05** | Accessibility | Hướng tới **WCAG 2.2 AA** ở các tiêu chí áp dụng: độ tương phản chữ ≥ 4.5:1 cả Light & Dark mode, nhãn form (`label`) đầy đủ, trạng thái `focus` rõ ràng, điều hướng được bằng bàn phím, `alt` cho ảnh bìa. |
| **NFR-06** | Tương thích trình duyệt | Hoạt động ổn định trên phiên bản mới của Chrome, Edge, Firefox và Safari (kiểm thử thực tế trên trình duyệt sẵn có + mô phỏng mobile). |
| **NFR-07** | Khả năng mở rộng | Cấu trúc code rõ ràng, đủ đáp ứng quy mô thử nghiệm tối thiểu vài trăm sách / vài nghìn chương và dễ mở rộng Phase 2 (Author CRUD, Comment, Rating, Forgot Password, i18n). |
| **NFR-08** | Độ ổn định | Xử lý lỗi tập trung ở cả Frontend và Backend; không sập trang khi ảnh lỗi hoặc API gián đoạn. |
| **NFR-09** | Bảo trì | Quản lý mã nguồn bằng Git rõ ràng; tách cấu hình qua `.env` / `.env.example`; có tài liệu cài đặt, migration, seed và kiểm thử. |
| **NFR-10** | SEO kỹ thuật | HTML ngữ nghĩa, URL thân thiện (slug) cho sách và chương công khai; title/meta động; gắn `noindex` cho trang Admin và trang cá nhân. |
| **NFR-11** | Sao lưu & Phục hồi | Có kịch bản backup/restore Database và kiểm thử phục hồi thành công (mục tiêu thực hành: sao lưu trước mỗi lần migration/deploy lớn; thời gian khôi phục dữ liệu mẫu < 15 phút). |
| **NFR-12** | Quyền riêng tư | Chỉ thu thập dữ liệu tối thiểu (email, tên hiển thị, lịch sử đọc); không lộ email/dữ liệu cá nhân ra API công khai; cho phép độc giả tự xóa lịch sử đọc. |

---

## 7. Quy tắc nghiệp vụ (Business Rules)

| Mã | Quy tắc |
|---|---|
| **BR-01** | Guest được đọc **100% chương đã công bố** của các sách đã công bố mà không cần đăng nhập. |
| **BR-02** | Email đăng ký là duy nhất (không phân biệt chữ hoa/thường); mật khẩu tối thiểu 8 ký tự (cho phép đến 128 ký tự) và không thuộc danh sách mật khẩu yếu phổ biến. |
| **BR-03** | Phải đăng nhập với vai trò Reader mới được lưu tủ sách và lưu lịch sử đọc trên máy chủ. |
| **BR-04** | Mỗi cặp `(Reader, Book)` chỉ tồn tại tối đa 1 bản ghi Bookmark (chống lưu trùng ở mức DB). |
| **BR-05** | Một sách có thể thuộc một hoặc nhiều thể loại (quan hệ nhiều–nhiều). |
| **BR-06** | Sách lưu tên tác giả dạng văn bản (`author_name`), mặc định `"Khuyết danh"` nếu bỏ trống (phù hợp truyện cổ tích, ngụ ngôn, truyền thuyết). |
| **BR-07** | Một sách có 0 hoặc nhiều chương; sách chưa có chương chỉ được lưu ở trạng thái `Nháp`. |
| **BR-08** | Số thứ tự chương (`chapter_number`) là duy nhất trong phạm vi một cuốn sách. |
| **BR-09** | Chỉ sách và chương đồng thời ở trạng thái `Đã công bố` mới hiển thị công khai (xem ma trận `BR-23`). |
| **BR-10** | Nội dung `Nháp` hoặc `Đã ẩn` chỉ Admin truy cập được; Guest/Reader truy cập trực tiếp qua URL/API trả về 404/403. |
| **BR-11** | Điều hướng Chương trước / Chương sau chỉ đi qua các chương `Đã công bố` theo thứ tự tăng dần. |
| **BR-12** | Mỗi cặp `(Reader, Book)` có tối đa 1 bản ghi lịch sử đọc. Khi Reader truy cập thành công một chương công khai, hệ thống **cập nhật chương gần nhất và thời điểm truy cập, bất kể thứ tự chương lớn hay nhỏ hơn** (VD: đang ở chương 10 quay lại mở chương 5 thì "Đọc tiếp" sẽ mở chương 5). |
| **BR-13** | Tùy chỉnh cỡ chữ và chế độ Sáng/Tối lưu cục bộ tại `localStorage` của trình duyệt trong MVP. |
| **BR-14** | Khi tài khoản Reader bị khóa (`locked`), tài khoản bị chặn đăng nhập mới và **mọi phiên đang hoạt động phải bị từ chối ngay** ở lần gọi API bảo vệ tiếp theo. Đổi mật khẩu cũng thu hồi các phiên cũ. |
| **BR-15** | Không cho phép xóa Thể loại đang được gắn với ít nhất 1 cuốn sách (phải gỡ hoặc chuyển thể loại trước). |
| **BR-16** | Ưu tiên thao tác `Ẩn` sách khi muốn giữ dữ liệu; nếu xóa cứng sách thì xóa theo tầng (cascade) chương, bookmark và lịch sử đọc liên quan (bắt buộc có hộp thoại xác nhận). |
| **BR-17** | Độc giả chỉ được xem, sửa, xóa dữ liệu cá nhân (hồ sơ, tủ sách, lịch sử) của chính mình. |
| **BR-18** | Chỉ Admin mới được thay đổi dữ liệu kho sách, chương, thể loại và khóa/mở khóa tài khoản. |
| **BR-19** | Quy tắc cập nhật `latest_chapter_at` cho danh sách "Mới cập nhật":<br>• Tạo chương `Nháp`: **không cập nhật**.<br>• Công bố chương mới lần đầu: **cập nhật**.<br>• Sửa lỗi chính tả chương cũ / đổi ảnh bìa hoặc mô tả sách: **không cập nhật**.<br>• Ẩn hoặc xóa chương mới nhất: **tính lại** từ thời điểm công bố của các chương công khai còn lại.<br>• Công bố lại chương từng bị ẩn: **không** tự động coi là chương mới (giữ thời điểm công bố lần đầu). |
| **BR-20** | Nội dung chương lưu ở định dạng **Plain text** phân đoạn theo dòng trống; ảnh bìa hợp lệ dạng upload (kiểm tra magic bytes, JPG/PNG/WebP ≤ 2MB) hoặc URL `https://` hiển thị trực tiếp phía client. |
| **BR-21** | Chỉ sử dụng tác phẩm tự biên soạn hoặc miền công cộng (Public Domain) sạch bản quyền; ghi rõ nguồn tác phẩm/bản dịch/ảnh trong metadata dữ liệu mẫu. |
| **BR-22** | **Xử lý chương đã đọc bị ẩn hoặc xóa:** Khi Reader bấm "Đọc tiếp" mà chương lưu trong lịch sử không còn công khai (bị ẩn/xóa), hệ thống không trả nội dung ẩn, hiển thị thông báo rõ ràng và điều hướng về **trang chi tiết sách** để chọn chương khác. Nếu cả cuốn sách không còn công khai, thông báo phù hợp và điều hướng về **tủ sách hoặc trang danh sách**. |
| **BR-23** | **Điều kiện & Ma trận xuất bản Sách × Chương:**<br>• Sách chỉ được chuyển sang `Đã công bố` khi có đủ thông tin bắt buộc và **ít nhất 1 chương `Đã công bố`**.<br>• Chương chỉ được công bố khi có tiêu đề, số thứ tự hợp lệ và nội dung không rỗng.<br>• **Ẩn sách** chặn lập tức toàn bộ chương của sách ở giao diện, API và URL trực tiếp.<br>• Nếu chương công khai cuối cùng của sách bị ẩn hoặc xóa, tự động chuyển sách về `Nháp` hoặc `Đã ẩn` (không để sách công khai rỗng 0 chương). |

**Ma trận hiển thị công khai (`BR-23`):**

| Trạng thái Sách | Trạng thái Chương | Kết quả với Guest / Reader |
|---|---|---|
| Nháp | Nháp / Đã công bố / Đã ẩn | Không công khai (sách & chương đều bị chặn) |
| Đã ẩn | Nháp / Đã công bố / Đã ẩn | Không công khai (chặn toàn bộ ở UI, API, URL trực tiếp) |
| Đã công bố | Nháp hoặc Đã ẩn | Sách hiện công khai; **chương đó không hiển thị và bị chặn truy cập** |
| Đã công bố | Đã công bố | Hiển thị và cho phép đọc 100% |

**Phân biệt 2 loại trạng thái của Sách:**
- **Tiến độ nội dung (`reading_status`):** `Đang ra (Ongoing)` | `Hoàn thành (Completed)` | `Tạm ngừng (Hiatus)`.
- **Trạng thái xuất bản (`publish_status`):** `Nháp (Draft)` | `Đã công bố (Published)` | `Đã ẩn (Hidden)`.

---

## 8. Phạm vi dự án theo lộ trình (Project Scope & Roadmap)

| Giai đoạn | Phạm vi | Trạng thái |
|---|---|---|
| **Giai đoạn 1 — MVP** | Đầy đủ `FR-01` → `FR-13` (Guest khám phá & đọc 100% chương công bố; Reader hồ sơ/đổi mật khẩu/tủ sách/lịch sử/đọc tiếp; Admin Dashboard + CRUD Thể loại/Sách/Chương + ảnh bìa + xuất bản + khóa/mở khóa độc giả; trang lỗi & thông tin dự án). | **Cam kết triển khai** |
| **Giai đoạn 2 — Enhancement** | Danh mục và hồ sơ tác giả, Top sách trên trang chủ, bảng sách mới cập nhật cho người đã đăng nhập, và gợi ý ảnh bìa từ Open Library. | Đã bổ sung giao diện sau MVP. Xem [sitemap và luồng người dùng](./03-ia-and-user-flow.md). |
| **Giai đoạn 2 — Hạng mục tiếp theo** | Đếm lượt xem và xếp hạng theo số lượt xem, khôi phục mật khẩu qua email, quản trị tác giả, bình luận, đánh giá sao, lọc nâng cao trạng thái/ngôn ngữ, Tags, thông báo theo sách theo dõi, báo cáo lỗi chương, đa ngôn ngữ UI và đồng bộ cài đặt đọc. | Đếm lượt xem đang phát triển cùng migration `V5`. Các hạng mục khác thuộc lộ trình sau MVP. |
| **Giai đoạn 3 — Advanced** | Gợi ý cá nhân hóa, vai trò Tác giả/Biên tập viên, đọc offline (PWA), sách nói (Audiobook). | Định hướng nâng cao |

*Lưu ý: Loại bỏ hoàn toàn các hạng mục thương mại (thanh toán, thành viên trả phí, quảng cáo) khỏi phạm vi dự án.*

---

## 9. Dữ liệu nghiệp vụ chính (Conceptual Entities — MVP)

*(Mức khái niệm nghiệp vụ; thiết kế ERD chi tiết, khóa ngoại, `first_published_at` và chỉ mục thực hiện ở Bước 6).*

| Thực thể | Thuộc tính nghiệp vụ chính |
|---|---|
| **User** | Email (unique), tên hiển thị, mật khẩu đã băm, vai trò (`reader` / `admin`), trạng thái (`active` / `locked`), mốc vô hiệu hóa phiên (`token_version` hoặc bảng Session), thời gian tạo/cập nhật. |
| **Category** | Tên thể loại, slug (unique), mô tả ngắn. |
| **Book** | Tên sách, slug (unique), tên tác giả (`author_name`), ngôn ngữ (`vi` / `en`), mô tả ngắn, ảnh bìa (`cover_image_url`), danh sách thể loại, tiến độ nội dung, trạng thái xuất bản, cờ nổi bật (`is_featured`), `latest_chapter_at`. |
| **Chapter** | Thuộc sách nào, số thứ tự chương (`chapter_number`), tiêu đề, nội dung Plain text, trạng thái xuất bản, thời điểm công bố lần đầu (`first_published_at`), thời gian tạo/cập nhật. |
| **Bookmark** | Độc giả, sách, thời gian lưu. |
| **ReadingHistory** | Độc giả, sách, chương truy cập gần nhất, thời điểm đọc gần nhất. |

---

## 10. Tham khảo UX/UI sản phẩm cùng phân khúc (Design Reference)

*(Tham khảo thuần về trải nghiệm đọc & thiết kế giao diện; không phân tích mô hình kinh doanh thương mại).*

| Nền tảng tham khảo | Điểm mạnh UX/UI cần học hỏi | Điểm cần tránh |
|---|---|---|
| **Standard Ebooks / Project Gutenberg** | Typography chuẩn mực cho văn học cổ điển, trình bày chữ dài sạch sẽ, dễ chịu cho mắt. | Giao diện khám phá hơi cổ điển, thiếu luồng tủ sách & đọc tiếp hiện đại. |
| **Wattpad** | Tủ sách cá nhân và khôi phục tiến độ đọc liền mạch trên di động. | Giao diện nhiều nhiễu xã hội, bắt đăng nhập sớm. |
| **TruyenFull / Dtruyen** | Thao tác đọc cực nhanh: chuyển chương trước/sau, chọn nhanh chương, đổi cỡ chữ & Dark Mode ngay tại trang đọc. | Bố cục rối, mật độ thông tin cao, chưa tối ưu thẩm mỹ văn học & WCAG. |

---

## 11. Định hướng công nghệ (Chưa khóa công nghệ ở Bước 1)

| Thành phần | Định hướng |
|---|---|
| **Mô hình** | Website động, quản trị tập trung, tối ưu tốc độ tải và SEO cho trang công khai. |
| **Frontend** | Responsive, Mobile-First cho màn hình đọc. |
| **Backend & Database** | Backend dùng chung cho mọi vai trò; ưu tiên **Cơ sở dữ liệu quan hệ (PostgreSQL / MySQL)** phù hợp dữ liệu quan hệ chặt chẽ. |
| **Xác thực & Phiên** | Session (cookie HttpOnly) hoặc JWT + kiểm tra trạng thái/thu hồi phiên phía server để đáp ứng `BR-14`. |
| **Lưu trữ ảnh bìa** | Object Storage gói miễn phí (hoặc lưu local khi dev) cho upload chính; URL `https://` hiển thị trực tiếp phía client. |

*(Chốt bộ công nghệ cụ thể tại **Bước 6 — Thiết kế kiến trúc kỹ thuật**).*

---

## 12. Bản quyền dữ liệu mẫu & Quyền riêng tư (Mức độ học tập)

- **Nguồn dữ liệu sạch:** Chỉ sử dụng tác phẩm tự biên soạn hoặc tác phẩm miền công cộng (Public Domain) — lưu ý kiểm tra riêng bản quyền của **bản dịch** và **ảnh bìa** (phân biệt rõ giấy phép Unsplash vs CC0). Ghi chú nguồn/tác giả/giấy phép gọn gàng trong file dữ liệu seed.
- **Dữ liệu Demo vs Dữ liệu Kiểm thử (Seed Script):**
  - **Bộ Demo (trình diễn):** 10–15 sách hợp pháp (cả tiếng Việt và tiếng Anh), đủ các thể loại văn học mục tiêu, mỗi sách 3–10 chương sạch sẽ.
  - **Bộ Kiểm thử (Stress/Edge-case seed):** Sinh tự động bằng script (~100 sách giả lập, ít nhất 1 sách có 200 chương, đủ trạng thái Nháp/Công bố/Ẩn, sách thiếu ảnh, tiêu đề dài, nội dung chứa ký tự HTML) để kiểm thử phân trang và ngoại lệ mà không cần nhập tay.
- **Quyền riêng tư:** Không thu thập dữ liệu nhạy cảm; dùng dữ liệu tài khoản thử nghiệm khi phát triển; hỗ trợ độc giả tự xóa lịch sử đọc.

---

## 13. Nguồn lực và giới hạn dự án (Đã chốt)

| Hạng mục | Thông số đã chốt |
|---|---|
| **Mục đích** | **Phi thương mại — phục vụ học tập & xây dựng Portfolio** (không quảng cáo, không thanh toán, không thu phí). |
| **Nhân sự** | Solo Developer (1 người) kết hợp AI hỗ trợ. |
| **Tiến độ mục tiêu** | **4 tuần** (mục tiêu chính), có phương án **6 tuần dự phòng** để ưu tiên học chắc & đảm bảo chất lượng. |
| **Hạ tầng** | Tận dụng máy cá nhân & các gói Free tier cho học tập/demo. |
| **Ngôn ngữ dữ liệu** | Tiếng Việt (`vi`) và Tiếng Anh (`en`); UI MVP mặc định Tiếng Việt. |
| **Chính sách đọc (Guest)** | Miễn phí **100% chương đã công bố**, không yêu cầu đăng nhập. |
| **Nội dung & Ảnh bìa** | Chương dạng **Plain text** phân đoạn; ảnh bìa **Upload chính** (kiểm tra magic bytes ≤ 2MB) + **URL `https://` phụ** (không server-fetch) + fallback mặc định. |

---

## 14. Tiêu chí nghiệm thu MVP (Acceptance Criteria)

| Mã / Liên kết | Tiêu chí chấp nhận có thể kiểm chứng |
|---|---|
| **AC-01 / FR-01** | Trang chủ hiển thị đúng sách nổi bật & mới cập nhật (`latest_chapter_at` giảm dần); tìm kiếm không phân biệt hoa/thường theo tên/tác giả, kết hợp được với lọc thể loại; phân trang đúng; không hiện sách Nháp/Ẩn. |
| **AC-02 / FR-02, BR-23** | Guest đọc 100% chương `Đã công bố` không cần đăng nhập; chuyển Trước/Sau đúng thứ tự, bỏ qua chương Nháp/Ẩn; truy cập URL trực tiếp chương Nháp/Ẩn hoặc chương thuộc sách Đã ẩn trả 404/403. |
| **AC-03 / FR-02, NFR-03** | Cỡ chữ & Sáng/Tối lưu đúng trên `localStorage`; nội dung chứa `<script>...` hiển thị dạng văn bản thuần, không thực thi. |
| **AC-04 / FR-03, BR-02,14** | Đăng ký chặn email trùng, mật khẩu < 8 ký tự hoặc quá yếu; đăng nhập/đăng xuất hoạt động đúng; đổi mật khẩu yêu cầu mật khẩu cũ và thu hồi phiên cũ. |
| **AC-05 / FR-04** | Reader lưu/xem/bỏ lưu Bookmark thành công, không trùng; không truy cập được tủ sách người khác. |
| **AC-06 / FR-05, BR-12,22** | Lịch sử cập nhật theo **chương truy cập gần nhất** (kể cả quay lại chương nhỏ hơn); khôi phục đúng khi đăng nhập lại; xóa lịch sử thành công; nếu chương/sách đã lưu bị ẩn/xóa thì báo rõ và chuyển hướng an toàn. |
| **AC-07 / FR-06–08,11** | Admin CRUD Thể loại, Sách (cờ nổi bật, VI/EN, upload file kiểm tra magic bytes & URL `https://`), Chương; chặn trùng thứ tự chương; chặn xóa thể loại đang sử dụng. |
| **AC-08 / FR-10, BR-19,23** | Xuất bản tuân thủ ma trận Sách × Chương; không công bố sách rỗng 0 chương công khai; `latest_chapter_at` chỉ tăng khi công bố chương mới lần đầu và tính lại khi ẩn/xóa chương mới nhất. |
| **AC-09 / FR-09, BR-14** | Admin khóa Reader → chặn đăng nhập mới và từ chối ngay phiên đang mở; mở khóa đăng nhập lại bình thường. |
| **AC-10 / FR-12** | Dashboard Admin hiển thị chính xác tổng số sách, chương, độc giả khớp DB. |
| **AC-11 / NFR-01..06, FR-13** | Guest/Reader bị chặn ở mọi API/route Admin; mật khẩu băm an toàn; sử dụng tốt trên Mobile/Desktop; Light/Dark đạt tương phản WCAG AA; đủ trang 404/500, loading, empty state; Lighthouse đạt `LCP ≤ 2,5s`, `CLS ≤ 0,1`. |
| **AC-12 / NFR-11** | Có Script Seed (Demo + Stress-test) và kịch bản Backup/Restore DB chạy kiểm chứng thành công. |

---

## 15. Checklist hoàn thành Bước 1

- [x] Mục đích học tập & Portfolio phi thương mại rõ ràng (đã lược bỏ toàn bộ hạng mục thương mại)
- [x] Vai trò Guest, Reader, Admin và Ma trận phân quyền đầy đủ
- [x] 13 Module chức năng (`FR-01` → `FR-13`) và lộ trình MVP vs Phase 2–3
- [x] Yêu cầu phi chức năng (`NFR-01` → `NFR-12`), tách bạch chỉ số Lab (LCP/CLS/TBT) vs thực tế (INP)
- [x] 23 Quy tắc nghiệp vụ (`BR-01` → `BR-23`), gồm đầy đủ ngoại lệ lịch sử, ẩn/xóa, xuất bản & bảo mật
- [x] Phân biệt rõ dữ liệu Demo vs dữ liệu Kiểm thử & nguồn sách sạch bản quyền
- [x] 12 Tiêu chí nghiệm thu (`AC-01` → `AC-12`) khớp hoàn toàn với yêu cầu

**Trạng thái:** **Hoàn thành Bước 1 (v1.2 Final)** → Chuyển sang [02-project-plan-pmp.md](./02-project-plan-pmp.md) và Bước 3 (IA & Wireframe).
