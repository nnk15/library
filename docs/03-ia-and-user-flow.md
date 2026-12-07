# TÀI LIỆU THIẾT KẾ — BƯỚC 3 (PHẦN 1–3): SITEMAP, KIẾN TRÚC THÔNG TIN & USER FLOW
**Dự án:** Website Thư viện & Đọc sách trực tuyến (`library`)  
**Giai đoạn:** 03 / 12 — Information Architecture & Wireframe (Phần 1, 2 & 3)  
**Phiên bản:** 1.1 (Đã phê duyệt — Chốt toàn bộ quyết định mở)  
**Căn cứ:** [01-research-and-discovery-srs.md](./01-research-and-discovery-srs.md) (v1.2), [02-project-plan-pmp.md](./02-project-plan-pmp.md) (v1.2)  
**Ngày cập nhật:** 2026-12-07

---

## Quyết định thiết kế đã chốt cho Bước 3 (làm căn cứ cho Wireframe & Bước 6)
1. **Slug chương (`chapter_slug`):** URL chương sử dụng `/books/:bookSlug/chapters/:chapterSlug` (duy nhất trong phạm vi cuốn sách, độc lập với `chapter_number` để không vỡ liên kết khi sắp xếp/chèn chương). Bổ sung cột `chapter_slug` vào thực thể `Chapter` ở Bước 6.
2. **Cổng đăng nhập:** Giữ cả `/login` (đăng nhập chung cho Reader & Admin; nếu Admin đăng nhập qua `/login?next=/account/...` thì bỏ qua `next` và chuyển thẳng tới `/admin`) và `/admin/login` (cổng riêng chỉ nhận vai trò `admin`). Tham số `next` chỉ chấp nhận đường dẫn nội bộ bắt đầu bằng `/` và khác `//` (chống Open Redirect).
3. **Lịch sử đọc khi chương bị xóa cứng (`BR-22`):** Giữ bản ghi `ReadingHistory` và đặt tham chiếu chương về `NULL` (`ON DELETE SET NULL`), thông báo rõ khi bấm "Đọc tiếp" và điều hướng về Trang chi tiết sách.
4. **Sách mất chương công khai cuối cùng (`BR-23`):** Tự động chuyển sách sang trạng thái **`Hidden` (Đã ẩn)** kèm thông báo rõ cho Admin.
5. **Kích thước phân trang mặc định:** **12 sách/trang** (chia hết cho grid 2 cột Mobile, 3 cột Tablet, 4 cột Desktop) và **50 chương/trang** cho mục lục.
6. **Nguồn & giấy phép sách:** Bổ sung trường tùy chọn `source_note` / `license_info` cho thực thể `Book` để hiển thị minh bạch trên trang Chi tiết sách.

---

## 1. Sitemap tổng thể (Đồng bộ Mục 2.3.3)

```mermaid
flowchart TD
    ROOT["Trang chủ (/) [INDEX]"]

    ROOT --> PUB["Nhánh Công khai (Guest / Reader / Admin)"]
    PUB --> BOOKS["Kho sách (/books) [INDEX]"]
    PUB --> AUTHORS["Danh mục tác giả (/authors) [INDEX]"]
    AUTHORS --> AUTHOR_DETAIL["Hồ sơ tác giả (/authors/:authorSlug) [INDEX]"]
    BOOKS --> BOOK_DETAIL["Chi tiết sách (/books/:bookSlug) [INDEX]"]
    BOOK_DETAIL --> CHAPTER["Đọc chương (/books/:bookSlug/chapters/:chapterSlug) [INDEX]"]

    ROOT --> AUTH["Nhánh Xác thực [NOINDEX]"]
    AUTH --> LOGIN["Đăng nhập (/login)"]
    AUTH --> REGISTER["Đăng ký (/register)"]

    ROOT --> ACC["Nhánh Độc giả (/account/*) [Reader | NOINDEX]"]
    ACC --> PROFILE["Hồ sơ cá nhân (/account/profile)"]
    ACC --> PASS["Đổi mật khẩu (/account/password)"]
    ACC --> SHELF["Tủ sách cá nhân (/account/bookshelf)"]
    ACC --> HIST["Lịch sử đọc (/account/history)"]

    ROOT --> ADM["Nhánh Quản trị (/admin/*) [Admin | NOINDEX]"]
    ADM --> ADM_LOGIN["Đăng nhập Admin (/admin/login)"]
    ADM --> ADM_DASH["Dashboard (/admin)"]
    ADM --> ADM_BOOKS["Quản lý sách (/admin/books)"]
    ADM_BOOKS --> ADM_B_NEW["Thêm sách (/admin/books/create)"]
    ADM_BOOKS --> ADM_B_EDIT["Sửa sách (/admin/books/:id/edit)"]
    ADM_BOOKS --> ADM_CH["Danh sách chương (/admin/books/:id/chapters)"]
    ADM_CH --> ADM_C_NEW["Thêm chương (/admin/books/:id/chapters/create)"]
    ADM_CH --> ADM_C_EDIT["Sửa chương (/admin/books/:id/chapters/:chapterId/edit)"]
    ADM --> ADM_CAT["Quản lý thể loại (/admin/categories)"]
    ADM_CAT --> ADM_CAT_NEW["Thêm thể loại (/admin/categories/create)"]
    ADM_CAT --> ADM_CAT_EDIT["Sửa thể loại (/admin/categories/:id/edit)"]
    ADM --> ADM_USR["Quản lý độc giả (/admin/users)"]
    ADM --> ADM_PROF["Hồ sơ Admin (/admin/profile)"]
    ADM --> ADM_PASS["Đổi mật khẩu Admin (/admin/password)"]

    ROOT --> SYS["Nhánh Thông tin & Hệ thống"]
    SYS --> ABOUT["Giới thiệu (/about) [INDEX]"]
    SYS --> TERMS["Điều khoản (/terms) [INDEX]"]
    SYS --> PRIV["Quyền riêng tư (/privacy) [INDEX]"]
    SYS --> CRED["Nguồn nội dung (/credits) [INDEX]"]
    SYS --> ERR["Trang lỗi HTTP (403 / 404 / 500) [NOINDEX]"]
```

---

## 2. Kiến trúc thông tin (IA), Điều hướng & Quy tắc URL

### 2.1. Taxonomy — Phân loại nội dung

#### 2.1.1. Các chiều phân loại
| Chiều phân loại | Giá trị / Quy tắc |
|---|---|
| **Thể loại (Category)** | 12 thể loại văn học một cấp; một sách thuộc một hoặc nhiều thể loại (quan hệ N–N). |
| **Ngôn ngữ (Language)** | Tiếng Việt (`vi`), Tiếng Anh (`en`). |
| **Tác giả (Author)** | Tên tác giả dạng văn bản (`author_name`); mặc định `"Khuyết danh"` nếu bỏ trống. |
| **Tiến độ nội dung** | `Đang ra (ongoing)`, `Hoàn thành (completed)`, `Tạm ngừng (hiatus)`. |
| **Cấu trúc phân cấp** | Kho sách → Sách / Tác phẩm → Mục lục → Chương. |

#### 2.1.2. Danh mục 12 thể loại văn học (MVP)
| STT | Thể loại | Slug |
|---|---|---|
| 1 | Tiểu thuyết | `tieu-thuyet` |
| 2 | Truyện ngắn | `truyen-ngan` |
| 3 | Truyện dài | `truyen-dai` |
| 4 | Cổ tích | `co-tich` |
| 5 | Truyền thuyết | `truyen-thuyet` |
| 6 | Ngụ ngôn | `ngu-ngon` |
| 7 | Ký sự | `ky-su` |
| 8 | Bút ký | `but-ky` |
| 9 | Tự truyện | `tu-truyen` |
| 10 | Tiểu sử | `tieu-su` |
| 11 | Tản văn | `tan-van` |
| 12 | Chính luận & Tiểu luận | `chinh-luan-tieu-luan` |

*(Chặn xóa thể loại đang có sách liên kết theo `BR-15`; MVP không dùng Tags hay thể loại cha–con).*

#### 2.1.3. Thuộc tính sách (Định hướng cho Wireframe & Bước 6)
| Thuộc tính | Tên trường dự kiến | Giá trị / Ghi chú |
|---|---|---|
| Tên sách | `title` | Văn bản bắt buộc |
| Định danh URL | `slug` | Chuỗi duy nhất toàn hệ thống |
| Thể loại | `categories` | ≥ 1 thể loại |
| Tác giả | `author_name` | Văn bản / mặc định `"Khuyết danh"` |
| Ngôn ngữ | `language` | `vi`, `en` |
| Mô tả | `description` | Văn bản mô tả ngắn |
| Ảnh bìa | `cover_image_url` | Upload (chính) hoặc URL `https://` (phụ) |
| Nguồn & giấy phép | `source_note`, `license_info` | Văn bản tùy chọn (ghi nhận nguồn tác phẩm/bản dịch/ảnh) |
| Tiến độ nội dung | `reading_status` | `ongoing`, `completed`, `hiatus` |
| Trạng thái xuất bản | `publish_status` | `draft`, `published`, `hidden` |
| Nổi bật | `is_featured` | `true` / `false` |
| Cập nhật chương | `latest_chapter_at` | Theo `BR-19` |

#### 2.1.4. Phạm vi hiển thị, tìm kiếm & lọc (MVP)
| Thuộc tính | Công khai | Tìm kiếm / Lọc MVP |
|---|---|---|
| Tên sách | Có | Tìm kiếm (`q`) |
| Tên tác giả | Có | Tìm kiếm (`q`) |
| Thể loại | Có | Bộ lọc (`category`) — kết hợp được với `q` |
| Ngôn ngữ | Có (hiển thị nhãn) | Chưa lọc (Phase 2) |
| Tiến độ nội dung | Có (hiển thị nhãn) | Chưa lọc (Phase 2) |
| Trạng thái xuất bản | Chỉ Admin | Chỉ Admin |
| Sách nổi bật | Có | Nhóm nổi bật (`sort=featured`) |
| `latest_chapter_at` | Có | Sắp xếp mới cập nhật (`sort=latest`) |

#### 2.1.5. Tổ chức nội dung trang chủ
- **Sách nổi bật:** Sách `published` có `is_featured = true`.
- **Sách mới cập nhật:** Sách `published`, sắp xếp `latest_chapter_at` giảm dần (có thứ tự phụ ổn định).
- **Khám phá thể loại:** Danh sách liên kết nhanh tới `/books?category=:slug`.
- **Đọc tiếp (nếu hiển thị):** Chỉ hiển thị với `Reader` đã đăng nhập, lấy từ lịch sử cá nhân.
- **Top sách** nằm ở sidebar bên phải từ `1160px`, hiển thị tối đa 6 sách và có các tab Ngày, Tuần, All. Ở bản phát hành `e973260`, thứ tự được tính từ danh sách sách nổi bật và sách mới cập nhật, dựa trên thời điểm cập nhật, cờ nổi bật và số chương. Đếm lượt xem theo ngày thuộc thay đổi `V5` đang phát triển.
- **Giới thiệu ngắn:** Giới thiệu dự án thư viện phi thương mại.

---

### 2.2. Hệ thống điều hướng (Navigation System)

#### 2.2.1. Global Navigation (Header)
| Mục menu | URL | Vai trò nhìn thấy |
|---|---|---|
| Logo / Trang chủ | `/` | Tất cả |
| Nổi bật | `/books?sort=featured` | Tất cả |
| Tác giả | `/authors` | Tất cả |
| Thể loại (Dropdown / Danh sách) | `/books?category=:slug` | Tất cả |
| Ô tìm kiếm | `/books?q=:keyword` | Tất cả |
| Đăng nhập / Đăng ký | `/login`, `/register` | Guest |
| Chuông thông báo | Bảng sách mới cập nhật, liên kết tới `/books?sort=latest` | Reader, Admin đã đăng nhập |
| Tủ sách / Lịch sử / Hồ sơ / Đăng xuất | `/account/bookshelf`, `/account/history`, `/account/profile` | Reader |
| Trang quản trị / Đăng xuất | `/admin` | Admin |

Lần đầu mở chuông sau khi tải trang, frontend lấy tối đa 5 sách mới cập nhật qua `GET /api/v1/books?sort=latest&page=1&pageSize=5`. Bảng có trạng thái đang tải, rỗng và lỗi có nút thử lại. Danh sách tải thành công được dùng lại khi mở bảng lần nữa. Mở chuông hoặc bấm **Đã đọc** lưu mốc xem trên trình duyệt, dùng để hiển thị chấm nhắc sau 24 giờ.

#### 2.2.2. Local Navigation (Sidebar / Tabs)
- **Khu vực Reader (`/account/*`):** Hồ sơ cá nhân, Tủ sách, Lịch sử đọc, Đổi mật khẩu (+ Đăng xuất trên menu tài khoản).
- **Khu vực Admin (`/admin/*`):** Dashboard, Quản lý sách *(quản lý chương đi từ từng sách)*, Thể loại, Độc giả, Hồ sơ quản trị / Đổi mật khẩu / Đăng xuất.

#### 2.2.3. Contextual, Breadcrumb, Footer & Mobile Navigation
- **Contextual:** Thẻ sách → Chi tiết sách; tên tác giả trên chi tiết sách → hồ sơ tác giả (`/authors/:authorSlug`); thẻ thể loại → lọc thể loại (`/books?category=...`); Chi tiết sách → Đọc từ đầu / Đọc tiếp / Lưu sách / Mục lục; Đọc chương → Trước / Chọn nhanh chương / Sau.
- **Breadcrumb:**
  - Chi tiết sách: `Trang chủ → Kho sách → Tên sách` *(không ép Thể loại vì 1 sách thuộc nhiều thể loại)*.
  - Đọc chương: `Trang chủ → Kho sách → Tên sách → Chương`.
  - Sửa chương Admin: `Admin → Quản lý sách → Tên sách → Chương → Chỉnh sửa`.
- **Footer:** Khám phá (Trang chủ, Kho sách, Thể loại) | Dự án (Giới thiệu) | Thông tin (Điều khoản, Quyền riêng tư) | Nguồn nội dung (`/credits`) | Ghi chú dự án học tập phi thương mại.
- **Trên di động**, header có logo, tài khoản và chọn giao diện. Thanh điều hướng gồm Trang chủ, Nổi bật, Tác giả và Thể loại. Ô tìm kiếm chuyển sang hàng riêng trên màn hình hẹp. Tủ sách và Lịch sử có lối vào riêng ở các trang dùng thanh điều hướng cá nhân.

#### 2.2.4. Điều hướng theo quyền truy cập
| Tình huống | Hành vi |
|---|---|
| Guest mở trang công khai | Cho phép |
| Guest bấm Lưu sách hoặc vào `/account/*` | Chuyển `/login?next=<đường-dẫn-nội-bộ-hợp-lệ>` |
| Guest vào `/admin/*` | Chuyển `/admin/login` |
| Reader vào `/admin/*` hoặc Admin vào `/account/*` | Trả `403` |
| Đã đăng nhập mở `/login` hoặc `/register` | Chuyển trang phù hợp vai trò (`/` cho Reader, `/admin` cho Admin) |
| Phiên hết hạn | Yêu cầu đăng nhập lại |
| Tài khoản bị khóa (`BR-14`) | Thu hồi phiên ngay, thông báo bị khóa; vẫn đọc công khai như Guest |
| Sách/chương Nháp, Ẩn hoặc không tồn tại | Trả `404` trên giao diện công khai |

---

### 2.3. Quy tắc URL, Phân trang, SEO & HTTP Status Code

#### 2.3.1. Quy tắc tạo và duy trì Slug
- Chữ thường (`lowercase`), phân cách bằng dấu gạch ngang `-`, bỏ dấu tiếng Việt (VD: *Dế Mèn Phiêu Lưu Ký* → `de-men-phieu-luu-ky`, *Pride and Prejudice* → `pride-and-prejudice`).
- Duy nhất trong phạm vi tương ứng (`categories.slug` unique toàn cục; `books.slug` unique toàn cục; `chapters.chapter_slug` unique theo `(book_id, chapter_slug)`). Nếu trùng thì tự thêm hậu tố phân biệt.
- **Ổn định:** Không tự đổi `slug` khi sửa tiêu đề sách/chương; `chapter_slug` độc lập với `chapter_number`.

#### 2.3.2. Danh sách URL Pattern chính thức
| Nhóm | Trang | URL Pattern | Indexing |
|---|---|---|---|
| Public | Trang chủ | `/` | `INDEX` |
| Public | Kho sách | `/books` | `INDEX` |
| Public | Danh mục và hồ sơ tác giả | `/authors`, `/authors/:authorSlug` | `INDEX` |
| Public | Chi tiết sách | `/books/:bookSlug` | `INDEX` |
| Public | Đọc chương | `/books/:bookSlug/chapters/:chapterSlug` | `INDEX` |
| Auth | Đăng nhập / Đăng ký | `/login`, `/register` | `NOINDEX` |
| Reader | Hồ sơ / Đổi mật khẩu | `/account/profile`, `/account/password` | `NOINDEX` |
| Reader | Tủ sách / Lịch sử đọc | `/account/bookshelf`, `/account/history` | `NOINDEX` |
| Admin | Đăng nhập Admin / Dashboard | `/admin/login`, `/admin` | `NOINDEX` |
| Admin | Quản lý sách | `/admin/books`, `/admin/books/create`, `/admin/books/:id/edit` | `NOINDEX` |
| Admin | Quản lý chương | `/admin/books/:id/chapters`, `.../create`, `.../:chapterId/edit` | `NOINDEX` |
| Admin | Quản lý thể loại | `/admin/categories`, `.../create`, `.../:id/edit` | `NOINDEX` |
| Admin | Quản lý độc giả & Hồ sơ | `/admin/users`, `/admin/profile`, `/admin/password` | `NOINDEX` |
| System | Giới thiệu / Điều khoản / Quyền riêng tư / Nguồn nội dung | `/about`, `/terms`, `/privacy`, `/credits` | `INDEX` |

#### 2.3.3. Query Parameters, Phân trang & Canonical
- **Kích thước phân trang đã chốt:** **12 sách/trang** (danh sách sách, tủ sách, lịch sử) và **50 chương/trang** (mục lục chi tiết sách).
- **Tham số query:**
  - `q`: từ khóa tìm kiếm (rỗng → bỏ tham số, hiển thị danh sách mặc định).
  - `category`: slug thể loại (không tồn tại → thông báo bộ lọc không hợp lệ).
  - `sort`: `latest` (mặc định, `latest_chapter_at` giảm dần) hoặc `featured` (nhóm nổi bật).
  - `page`: số trang (`page=1` chuẩn hóa bỏ khỏi URL; đổi `q`/`category`/`sort` tự đặt lại trang 1; `page` vượt phạm vi ở trang công khai trả `404`).
  - `next`: đường dẫn quay lại sau đăng nhập — **chỉ nhận path nội bộ bắt đầu bằng `/` và khác `//`** (chống Open Redirect); Admin đăng nhập qua `/login` bỏ qua `next` nếu trỏ tới `/account/*`.
- **Indexing & Canonical:** Trang tìm kiếm/lọc/sắp xếp gắn `NOINDEX`; các trang phân trang hợp lệ đặt canonical theo chính URL trang đó (không gộp canonical mọi trang về trang 1); không chặn `robots.txt` với trang cần crawler đọc `NOINDEX`.

#### 2.3.4. Quy ước HTTP Status Code
`200` (OK), `201` (Created), `204` (No Content), `301` (URL đổi vĩnh viễn), `302/303` (Redirect auth/form), `400` (Bad Request), `401` (API chưa xác thực), `403` (Không đủ quyền), `404` (Không tồn tại hoặc nội dung Nháp/Ẩn ở giao diện công khai), `409` (Trùng email / trùng slug / trùng thứ tự chương), `422` (Validation lỗi), `429` (Vượt rate limit), `500` (Lỗi máy chủ).

---

## 3. User Flow (`UF-01` → `UF-20`) & Ma trận ngoại lệ (`EX-01` → `EX-25`)

### 3.1. Tổng hợp 20 User Flow

| Mã | Tên luồng | Vai trò | SRS | Luồng chính & Nhánh ngoại lệ trọng tâm |
|---|---|---|---|---|
| **UF-01** | Khám phá, tìm kiếm & lọc sách | Tất cả | `FR-01` | Trang chủ → Kho sách → nhập `q` và/hoặc lọc `category` → chọn sách → kiểm tra công khai → Chi tiết sách.<br>*Ngoại lệ:* `q` rỗng → mặc định; không kết quả/lọc sai → Empty State + đặt lại; sách vừa ẩn/xóa → 404; lỗi mạng → báo thử lại. |
| **UF-02** | Đọc sách & chuyển chương | Tất cả | `FR-02` | Chi tiết sách → Đọc từ đầu / chọn chương → kiểm tra sách & chương cùng `Published` → hiển thị Plain text → Reader tự lưu lịch sử (`BR-12`) → chuyển Trước/Sau/Mục lục.<br>*Ngoại lệ:* sách/chương không công khai → 404; chương đầu/cuối → disable nút; lưu lịch sử lỗi → vẫn đọc được & thông báo nhẹ. |
| **UF-03** | Tùy chỉnh trải nghiệm đọc | Tất cả | `FR-02` | Đọc `localStorage` khi mở chương → đổi cỡ chữ / Sáng–Tối → áp dụng ngay & lưu lại.<br>*Ngoại lệ:* dữ liệu lưu lỗi hoặc bị chặn ghi → dùng mặc định/áp dụng tạm trong phiên, không gián đoạn đọc. |
| **UF-04** | Đăng ký tài khoản | Guest | `FR-03` | `/register` → nhập tên, email, mật khẩu (≥ 8 ký tự), xác nhận → validate + kiểm tra email duy nhất → tạo `Reader` (server gán role) → chuyển `/login` (kèm ghi chú MVP chưa có Forgot Password).<br>*Ngoại lệ:* email sai/trùng, mật khẩu ngắn/yếu/không khớp, vượt rate limit. |
| **UF-05** | Đăng nhập | Guest | `FR-03` | `/login` → nhập email/mật khẩu → check rate limit → xác thực → check `active` → tạo phiên → Reader về `next` hợp lệ hoặc `/`; Admin bỏ qua `next` thuộc `/account/*` và vào `/admin`.<br>*Ngoại lệ:* sai thông tin, tài khoản bị khóa (`BR-14`), vượt rate limit, `next` không hợp lệ. |
| **UF-06** | Đăng xuất | Reader, Admin | `FR-03` | Chọn Đăng xuất → hủy phiên tại server → xóa trạng thái client → về trang công khai/đăng nhập (giữ tùy chỉnh đọc `localStorage`).<br>*Ngoại lệ:* hủy phiên lỗi → báo thử lại, không báo thành công giả. |
| **UF-07** | Lưu & bỏ lưu sách | Reader | `FR-04` | Chi tiết sách → bấm Lưu → xác thực Reader & sách công khai → tạo Bookmark (chống trùng) → xem/bỏ lưu tại `/account/bookshelf`.<br>*Ngoại lệ:* Guest bấm Lưu → chuyển `/login?next=/books/:bookSlug` rồi quay lại xác nhận lưu; Admin không có quyền; sách ẩn không lưu mới. |
| **UF-08** | Lưu lịch sử & Đọc tiếp | Reader | `FR-05` | Mở chương công khai → `UPSERT` lịch sử theo `(Reader, Book)` bất kể thứ tự chương lớn/nhỏ (`BR-12`) → bấm "Đọc tiếp" từ Lịch sử/Tủ sách/Chi tiết → mở chương gần nhất.<br>*Ngoại lệ:* chương bị ẩn/xóa (`last_chapter_id = NULL` hoặc `Hidden`) → báo rõ & về Chi tiết sách (`BR-22`); sách bị ẩn/xóa → báo rõ & về Tủ sách/Kho sách. |
| **UF-09** | Xóa lịch sử đọc | Reader | `FR-05` | `/account/history` → chọn xóa mục (hoặc xóa lịch sử) → hộp thoại xác nhận → check sở hữu → xóa → cập nhật danh sách/Empty State *(không ảnh hưởng Bookmark)*. |
| **UF-10** | Cập nhật hồ sơ cá nhân | Reader, Admin | `FR-03` | `/account/profile` hoặc `/admin/profile` → sửa tên hiển thị → validate & check sở hữu → lưu *(MVP không cho tự đổi email/role/status)*. |
| **UF-11** | Đổi mật khẩu | Reader, Admin | `FR-03` | `/account/password` hoặc `/admin/password` → nhập mật khẩu hiện tại + mới → xác thực mật khẩu cũ → băm & lưu → **thu hồi toàn bộ phiên cũ (`BR-14`)** → yêu cầu đăng nhập lại. |
| **UF-12** | Đăng nhập quản trị | Admin | `FR-03` | Mở `/admin/*` → chưa có phiên thì chuyển `/admin/login` → xác thực + kiểm tra role `Admin` & `active` → `/admin`.<br>*Ngoại lệ:* tài khoản `Reader` đăng nhập tại `/admin/login` bị từ chối quyền quản trị; gọi trực tiếp API Admin trả `403`. |
| **UF-13** | Xem Dashboard | Admin | `FR-12` | `/admin` → tải tổng số sách (theo trạng thái), tổng chương, tổng độc giả → hiển thị.<br>*Ngoại lệ:* Loading State, rỗng hiện số `0`, lỗi tải cho thử lại. |
| **UF-14** | Quản lý thể loại | Admin | `FR-08` | `/admin/categories` → Thêm/Sửa (tên, slug, mô tả, check trùng) hoặc Xóa → kiểm tra sách liên kết → xác nhận → xóa.<br>*Ngoại lệ:* đang có sách liên kết → chặn xóa (`BR-15`). |
| **UF-15** | Quản lý sách & ảnh bìa | Admin | `FR-06, 11` | `/admin/books` → Thêm/Sửa sách (metadata, ≥ 1 thể loại, `source_note`/`license_info`, tiến độ, cờ nổi bật) → Upload hoặc lưu URL `https://`. Admin có thể tìm ảnh gợi ý từ Open Library ngay trong trình duyệt rồi chọn URL để lưu. Ảnh fallback hiển thị khi thiếu ảnh.<br>*Ngoại lệ:* file giả định dạng/quá 2MB, URL không HTTPS, sách mới chưa có chương lưu `Draft`. |
| **UF-16** | Quản lý chương | Admin | `FR-07` | `/admin/books/:id/chapters` → Thêm/Sửa (số thứ tự, tiêu đề, Plain text) hoặc Sắp xếp thứ tự → check không trùng thứ tự trong cùng sách → lưu *(sắp xếp không làm đổi `chapter_slug`)*. |
| **UF-17** | Quản lý trạng thái xuất bản | Admin | `FR-10` | Chuyển `Draft → Published ↔ Hidden` cho Sách/Chương theo ma trận `BR-23` & cập nhật `latest_chapter_at` theo `BR-19`.<br>*Ngoại lệ:* chặn công bố sách thiếu dữ liệu hoặc 0 chương công khai; chặn công bố chương thiếu tiêu đề/nội dung. |
| **UF-18** | Ẩn & xóa nội dung | Admin | `FR-06, 07, 10` | Chọn Ẩn hoặc Xóa cứng → cảnh báo & xác nhận → cập nhật/xóa trong transaction → tính lại `latest_chapter_at` (`BR-19`).<br>*Quyết định đã chốt:* Ẩn sách chặn toàn bộ chương; xóa cứng sách cascade chương/bookmark/lịch sử (`BR-16`); xóa cứng chương đặt `ReadingHistory.last_chapter_id = NULL`; **mất chương công khai cuối cùng → tự động chuyển sách sang `Hidden` (`BR-23`)**. |
| **UF-19** | Quản lý & khóa độc giả | Admin | `FR-09` | `/admin/users` → tìm Reader → Khóa / Mở khóa → xác nhận → cập nhật trạng thái; nếu khóa thì **thu hồi phiên ngay (`BR-14`)**.<br>*Ngoại lệ:* chặn khóa chính mình / không phải Reader; mở khóa xong phiên cũ vẫn hết hiệu lực, phải đăng nhập mới. |
| **UF-20** | Xử lý lỗi & truy cập trái phép | Tất cả | `FR-13, NFR-03` | Route/tài nguyên không có → `404`; chưa đăng nhập → Redirect Login / API `401`; sai quyền → `403`; lỗi máy chủ → `500` / Error State (không lộ stack trace). |

### 3.2. Ma trận ngoại lệ toàn hệ thống (`EX-01` → `EX-25`)
| Mã | Ngoại lệ | Xử lý chuẩn |
|---|---|---|
| `EX-01` | Không tìm thấy kết quả | Empty State + nút đặt lại bộ lọc |
| `EX-02` | Trang / tài nguyên không tồn tại | Trang 404 + nút về Trang chủ / Kho sách |
| `EX-03` | Chưa đăng nhập | Redirect Login (giữ `next` hợp lệ) hoặc API `401` |
| `EX-04` | Không có quyền | Trang `403` hoặc API `403` |
| `EX-05` | Phiên hết hạn | Chuyển đăng nhập lại |
| `EX-06` | Tài khoản bị khóa | Thu hồi phiên, thông báo bị khóa |
| `EX-07` | Mật khẩu không hợp lệ | Báo lỗi tại trường nhập |
| `EX-08` | Email đăng ký trùng | Báo lỗi trùng email (`409`/`422`) |
| `EX-09` | Vượt rate limit đăng nhập | Thông báo tạm giới hạn (`429`) |
| `EX-10` | Bookmark trùng | Không tạo trùng, giữ trạng thái đã lưu |
| `EX-11` | Sách bị ẩn / xóa | Trả `404` công khai; điều hướng an toàn từ Tủ sách/Lịch sử |
| `EX-12` | Chương đã lưu bị ẩn / xóa | Thông báo rõ & chuyển về Chi tiết sách (`BR-22`) |
| `EX-13` | Chương đầu / cuối | Vô hiệu hóa nút Trước / Sau tương ứng |
| `EX-14` | Trùng thứ tự chương | Chặn lưu & báo lỗi (`409`) |
| `EX-15` | Xóa thể loại đang dùng | Chặn xóa (`BR-15`) |
| `EX-16` | Công bố chưa đủ điều kiện | Chặn công bố & nêu rõ lý do (`BR-23`) |
| `EX-17` | Upload file sai định dạng/dung lượng | Kiểm tra magic bytes, từ chối file (`422`) |
| `EX-18` | Ảnh bìa lỗi khi tải | Hiển thị ảnh Fallback mặc định |
| `EX-19` | URL ảnh không phải HTTPS | Báo lỗi validation |
| `EX-20` | Hủy hộp thoại xác nhận | Không thay đổi dữ liệu |
| `EX-21` | Mất kết nối / lỗi tải API | Error State + nút thử lại |
| `EX-22` | Lỗi máy chủ | Trang `500` / thông báo thân thiện |
| `EX-23` | Tủ sách / Lịch sử trống | Empty State + CTA khám phá kho sách |
| `EX-24` | Truy cập dữ liệu người khác | Backend từ chối (`403`/`404`) |
| `EX-25` | `localStorage` lỗi / bị chặn | Dùng cài đặt mặc định hoặc trong phiên hiện tại |

### 3.3. Ma trận liên kết `UF ↔ SRS ↔ PMP ↔ QA`
| User Flow | Yêu cầu SRS | Backlog | Test Case |
|---|---|---|---|
| `UF-01` | `FR-01` | `PB-06..08` | `T01, T21` |
| `UF-02` | `FR-02` | `PB-09` | `T02, T10, T14` |
| `UF-03` | `FR-02` | `PB-10` | `T03, T11` |
| `UF-04, 05, 06, 12` | `FR-03` | `PB-01` | `T04, T09, T13, T18` |
| `UF-07` | `FR-04` | `PB-12` | `T05, T09` |
| `UF-08, 09` | `FR-05` | `PB-13` | `T06, T09, T15, T16` |
| `UF-10, 11` | `FR-03` | `PB-11` | `T05, T17, T18` |
| `UF-13` | `FR-12` | `PB-05` | `T13` |
| `UF-14` | `FR-08` | `PB-02` | `T07` |
| `UF-15` | `FR-06, 11` | `PB-03` | `T07, T19` |
| `UF-16` | `FR-07` | `PB-04` | `T07, T08, T10` |
| `UF-17, 18` | `FR-06, 07, 10` | `PB-03, 04` | `T08, T14, T15` |
| `UF-19` | `FR-09` | `PB-05` | `T09, T13` |
| `UF-20` | `FR-13, NFR-03` | `PB-14, 15` | `T09, T11, T20` |

---

## 4. Checklist Phần 1–3 & Tiến độ Bước 3

- [x] **Phần 1 — Sitemap:** Đầy đủ 5 nhánh (Public, Auth, Reader, Admin, System) & phân quyền/indexing.
- [x] **Phần 2 — IA, Navigation & URL:** Đủ 12 thể loại, thuộc tính sách, 7 lớp điều hướng, quy tắc slug (`chapter_slug`), phân trang (`12 sách / 50 chương`), SEO & HTTP status codes.
- [x] **Phần 3 — User Flow & Ngoại lệ:** Đủ 20 luồng (`UF-01 → UF-20`), 25 ngoại lệ (`EX-01 → EX-25`) và ma trận truy vết.
- [x] **Phần 4 — Wireframe (31 màn hình, Desktop & Mobile):** Hoàn thiện tại [step3-wireframe-prototype.html](./prototypes/step3-wireframe-prototype.html) (chế độ *Wireframe*).
- [x] **Phần 5 — Low-fidelity Prototype tương tác:** Hoàn thiện tại [step3-wireframe-prototype.html](./prototypes/step3-wireframe-prototype.html) (chế độ *Prototype*, đầy đủ 3 vai trò & 7 tình huống ngoại lệ).
- [x] **Phần 6 — Rà soát & Phê duyệt hoàn tất Bước 3:** Đạt 100% điều kiện hoàn thành **Giai đoạn 03 / 12** → Sẵn sàng chuyển sang **Bước 4 / 12 — Thiết kế giao diện và trải nghiệm (UI/UX Design & Design System)**.
