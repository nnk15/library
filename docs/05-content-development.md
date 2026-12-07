# TÀI LIỆU XÂY DỰNG VÀ BIÊN TẬP NỘI DUNG — BƯỚC 5
**Dự án:** Website Thư viện & Đọc sách trực tuyến (`library`)  
**Giai đoạn:** 05 / 12 — Content Development  
**Phiên bản:** 1.0 (Final — Đã chuẩn hóa JSON & sẵn sàng nạp Seed ở Bước 6–7)  
**Căn cứ:** [01-research-and-discovery-srs.md](./01-research-and-discovery-srs.md) (v1.2), [02-project-plan-pmp.md](./02-project-plan-pmp.md) (v1.2), [03-ia-and-user-flow.md](./03-ia-and-user-flow.md) (v1.1), [04-ui-ux-design.md](./04-ui-ux-design.md) (v1.2)  
**Ngày cập nhật:** 2026-12-07

---

## 1. Chiến lược & Danh mục tài nguyên Bước 5
Phạm vi phi thương mại (học tập & Portfolio): chuẩn bị đầy đủ dữ liệu mẫu sạch bản quyền, UI copy chuẩn tiếng Việt cho toàn bộ 25 ngoại lệ, 4 trang thông tin tĩnh, mẫu SEO động và đặc tả dữ liệu kiểm thử Stress-test để nạp thẳng vào Database ở Bước 6–7.

| Nhóm nội dung | File đầu ra thực tế trong dự án | Nội dung chính |
|---|---|---|
| **12 Thể loại văn học** | [categories.json](../content/categories.json) | 12 thể loại chuẩn kèm `slug` duy nhất & mô tả ngắn |
| **12 Tác phẩm Demo (VI/EN)** | [books.json](../content/demo/books.json) | 8 sách VI + 4 sách EN; đủ 12 thể loại; có **3 sách đa thể loại** (`D01, D08, D11`), **2 sách `"Khuyết danh"`** (`D05, D06`), phân bổ đủ `completed` (7) / `ongoing` (3) / `hiatus` (2), đa dạng tác giả để test tìm kiếm |
| **36 Chương Plain text** | [chapters.json](../content/demo/chapters.json) | 3 chương/sách, chuẩn UTF-8 NFC, xuống dòng LF, phân đoạn `\n\n`, không chứa HTML |
| **UI Copy, 4 trang tĩnh & SEO** | [pages-and-copy.json](../content/system/pages-and-copy.json) | 4 trang `/about, /terms, /privacy, /credits`; 25 thông báo `EX-01..25`; Toast/CTA & 5 mẫu SEO Title/Meta |
| **Sổ nguồn & giấy phép** | [rights-register.json](../content/rights-register.json) | Xác minh nguồn tự biên soạn (AI hỗ trợ) & chính sách bìa Fallback `2:3` cho từng mã `D01..D12` |

---

## 2. Quy chuẩn biên tập, Ảnh bìa & Xuất bản

### 2.1. Quy chuẩn văn bản & dữ liệu
- **Mã hóa & định dạng:** UTF-8 chuẩn hóa Unicode **NFC**, thống nhất xuống dòng **LF (`\n`)**, không BOM, không ký tự điều khiển lạ.
- **Plain text an toàn (`BR-20`, `NFR-03`):** Phân đoạn bằng 1 dòng trống (`\n\n`); không lưu hoặc render HTML/Markdown; ký tự `< > & "` luôn được escape thành văn bản thuần.
- **Tiêu đề & Slug:** Không gõ lặp `"Chương 1:"` vào tiêu đề chương nếu UI đã hiển thị `chapter_number`; giữ ổn định `slug` và `chapter_slug` khi sửa tiêu đề hoặc sắp xếp lại thứ tự.
- **Ảnh bìa (`FR-11`):** Tỷ lệ `2:3` (khuyến nghị `600×900px`, tối đa `2MB`, kiểm tra magic bytes khi upload); toàn bộ 12 sách Demo mặc định dùng `cover_image_url = null` để trình diễn **Fallback Cover `2:3`** sạch bản quyền; quy chuẩn `alt`: `"Ảnh bìa cuốn [Tên sách] — [Tên tác giả]"`.

### 2.2. Quy trình xuất bản chuẩn (`BR-19`, `BR-23`)
`Chuẩn bị metadata → Biên tập chương → Xác minh nguồn/giấy phép → Nhập sách (Draft) → Nhập chương (Draft) → Công bố chương (Published, ghi first_published_at) → Công bố sách (Published khi có ≥ 1 chương Published) → Tính latest_chapter_at = max(first_published_at)`.
- Ẩn/xóa chương `Published` cuối cùng → sách tự động chuyển sang **`Hidden`**; xóa cứng chương đặt `ReadingHistory.last_chapter_id = NULL` (`BR-22`); công bố lại chương cũ giữ nguyên `first_published_at` (`BR-19`).

### 2.3. Ghi nguồn ảnh chân dung và ảnh bìa ngoài

[Sổ nguồn hiện tại](../content/rights-register.json) ghi nguồn cho bộ 12 tác phẩm demo. Áp dụng các trường sau khi rà soát ảnh đã dùng và trước khi thêm ảnh chân dung hoặc ảnh bìa mới từ Wikimedia, Open Library hay nguồn khác.

| Trường | Cách ghi |
|---|---|
| Tài nguyên | Loại ảnh, slug sách hoặc tác giả và URL ảnh hiển thị. |
| Nguồn gốc | URL trang gốc có thông tin về ảnh, kèm tên tác giả ảnh hoặc đơn vị cung cấp. |
| Giấy phép | Tên giấy phép hoặc căn cứ cho phép sử dụng, kèm liên kết đến điều khoản áp dụng cho ảnh đó. |
| Ghi công | Nội dung và vị trí ghi công khi nguồn yêu cầu. |
| Rà soát | Ngày kiểm tra, người kiểm tra và trạng thái đã xác minh hoặc đang chờ xác minh. |

Admin có thể chọn URL bìa từ gợi ý Open Library. Kiểm tra thông tin nguồn của ảnh được chọn trước khi lưu và ghi lại trong hồ sơ biên tập. Với ảnh chưa xác minh được, dùng ảnh bìa mặc định hoặc chữ cái đại diện cho tác giả trong thời gian chờ rà soát. [Dữ liệu hồ sơ tác giả](../frontend/src/content/authors.json).

---

## 3. Template SEO Title & Meta Description (`NFR-10`)

| Loại trang | Mẫu `<title>` | Mẫu `<meta name="description">` | Indexing |
|---|---|---|---|
| **Trang chủ (`/`)** | `Library — Thư viện đọc sách & văn học trực tuyến` | `Khám phá kho tác phẩm văn học tiếng Việt và tiếng Anh — đọc miễn phí 100% chương đã công bố...` | `INDEX` |
| **Kho sách (`/books`)** | `Kho sách trực tuyến \| Library` | `Tìm kiếm theo tên sách, tác giả và lọc theo 12 thể loại văn học...` | `INDEX` (mặc định) / `NOINDEX` (khi lọc/tìm) |
| **Chi tiết sách** | `{bookTitle} — {authorName} \| Library` | ~155 ký tự đầu từ `book.description` | `INDEX` |
| **Đọc chương** | `{chapterTitle} — {bookTitle} \| Library` | `Đọc {chapterTitle} của tác phẩm {bookTitle} ({authorName}) miễn phí tại Library.` | `INDEX` |
| **Auth / Reader / Admin** | `{pageTitle} \| Library` | Không bắt buộc | `NOINDEX` |

---

## 4. Đặc tả dữ liệu Stress-Test / Edge-Case (Cho Seed Script Bước 6–7)

*(Tuyệt đối chỉ chạy trên môi trường Local/Staging test — **không** nạp lên Production).*

| Nhóm dữ liệu | Quy tắc sinh tự động (`PB-00.12`) | Mục đích kiểm thử |
|---|---|---|
| **100 sách giả lập** | `stress-001` → `stress-100`: **73 Published** (7 trang × 12 sách, trang cuối đúng 1 sách), **14 Draft**, **13 Hidden**; luân phiên VI/EN và 12 thể loại | `T01, T21` (phân trang biên, lọc, ẩn/nháp) |
| **497 chương** | Sách `stress-001` có **200 chương Published** (4 trang × 50 chương); 99 sách còn lại mỗi sách 3 chương | `T02, T21` (mục lục dài, chuyển chương) |
| **Ngoại lệ UI & tìm kiếm** | Tiêu đề rất dài, mô tả dài, tên tiếng Việt có/không dấu, URL ảnh lỗi, thiếu ảnh | `T01, T11, T19` |
| **An toàn nội dung** | Chuỗi `<b>Văn bản</b>`, ký tự `< > & "` và `<script>alert('xss')</script>` phải hiển thị dạng chữ thuần | `T10` (chống XSS) |
| **Tài khoản & Lịch sử** | Reader A, Reader B, Admin test; Bookmark chống trùng; lịch sử trỏ chương `Hidden` và `last_chapter_id = NULL`; kịch bản khóa tài khoản | `T04–T06, T09, T13–T18` |

---

## 5. Checklist hoàn thành Bước 5

- [x] Chuẩn hóa 12 thể loại văn học vào [categories.json](../content/categories.json)
- [x] Hoàn thiện 12 tác phẩm Demo VI/EN (đa dạng tác giả, `Khuyết danh`, đa thể loại, đủ 3 `reading_status`) & 36 chương Plain text vào [books.json](../content/demo/books.json) và [chapters.json](../content/demo/chapters.json)
- [x] Hoàn thiện 4 trang thông tin tĩnh, UI Copy (25 ngoại lệ `EX-01..25`), Toast/CTA & 5 mẫu SEO vào [pages-and-copy.json](../content/system/pages-and-copy.json)
- [x] Hoàn thiện sổ nguồn & xác nhận sạch bản quyền tại [rights-register.json](../content/rights-register.json)
- [x] Hoàn thiện đặc tả bộ dữ liệu Stress-Test (100 sách / 497 chương / 200 chương) cho Bước 6

**Trạng thái:** **Hoàn thành Bước 5 / 12 (v1.0 Final)** → Sẵn sàng chuyển sang **Bước 6 / 12 — Thiết kế kiến trúc kỹ thuật (Technical Architecture: Tech Stack, ERD, API Contract & Bảo mật)**.
