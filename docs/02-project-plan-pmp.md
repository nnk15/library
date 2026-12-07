# KẾ HOẠCH QUẢN LÝ DỰ ÁN (PMP) — BƯỚC 2: LẬP KẾ HOẠCH DỰ ÁN
**Dự án:** Website Thư viện & Đọc sách trực tuyến (`library`)  
**Giai đoạn:** 02 / 12 — Project Planning  
**Phiên bản:** 1.2 (Final — Phi thương mại / Học tập, đồng bộ SRS v1.2)  
**Trạng thái:** Đã hoàn thiện, rà soát và khóa kế hoạch Bước 2  
**Tài liệu đầu vào:** [01-research-and-discovery-srs.md](./01-research-and-discovery-srs.md)  
**Ngày cập nhật:** 2026-12-01  

---

## Tổng quan
Kế hoạch này kế thừa **SRS v1.2 (Bước 1)**, được thiết kế tinh gọn cho **dự án học tập & portfolio phi thương mại** theo mô hình **Solo Developer + AI đồng hành**. Lược bỏ toàn bộ các nội dung thương mại, dự toán tài chính, RACI và nghi thức họp nhóm; tập trung vào quản lý **phạm vi học tập**, **quỹ giờ thực tế**, **chất lượng kỹ thuật**, **bảo mật** và **kiểm thử**.

| Hạng mục | Thông số đã chốt |
|---|---|
| **Mục đích** | Phi thương mại — học tập toàn quy trình 12 bước & xây dựng Portfolio. |
| **Mô hình thực hiện** | Solo Developer (1 người) + AI hỗ trợ thiết kế, lập trình, review mã và sinh test. |
| **Phạm vi phát hành** | MVP 1.0 khớp SRS v1.2 (`FR-01` → `FR-13`, `BR-01` → `BR-23`; 3 vai trò: Guest, Reader, Admin). |
| **Phương pháp** | Agile tinh gọn + Kanban (`WIP = 1`) + phát triển theo lát cắt dọc (*Vertical Slice*). |
| **Tiến độ & Quỹ giờ** | **Mục tiêu chính: 4 tuần** (nếu dành ~20–23h/tuần để đủ quỹ chính 63–74h + 20% dự phòng).<br>**Phương án dự phòng: 6 tuần** (nếu dành ~13–15h/tuần hoặc cần thời gian tìm hiểu công nghệ mới). |
| **Công nghệ** | Chưa khóa ở Bước 2; đánh giá và chốt tại **Bước 6** (sau đó rà soát lại ước lượng giờ nếu cần). |

---

## 1. Phương pháp thực hiện và phạm vi

### 1.1. Agile tinh gọn + Kanban (Solo + AI)
Phát triển theo từng **lát cắt nghiệp vụ hoàn chỉnh (Vertical Slice)**: giao diện + xử lý API + cơ sở dữ liệu + kiểm thử, tránh làm dàn trải toàn bộ UI tĩnh rồi mới ghép backend.

| Hoạt động | Nhịp thực hiện |
|---|---|
| **Lập kế hoạch tuần** | Đầu tuần: chọn các mã `PB` phù hợp quỹ giờ thực tế (~80% cho việc chính, 20% dự phòng sửa lỗi). |
| **Thực hiện** | Bám sát `WIP = 1`; ghi nhận nhanh lỗi và vướng mắc phát sinh trong phiên làm việc. |
| **Review & Test** | Tách phiên test riêng sau khi code xong từng `PB`; AI hỗ trợ review diff & sinh test, **nhưng kết quả chạy test thực tế mới là bằng chứng đạt DoD**. |
| **Mốc kiểm soát (Milestone)** | Cuối mỗi tuần: chạy thử luồng đầu–cuối, đối chiếu SRS/AC và điều chỉnh kế hoạch tuần kế tiếp. |

### 1.2. Phạm vi phát hành (Đồng bộ SRS v1.2)
- **MVP 1.0 (Cam kết thực hiện):** Toàn bộ `FR-01` → `FR-13` (Guest khám phá & đọc 100% chương công bố; Reader hồ sơ, đổi mật khẩu, tủ sách Bookmark, lịch sử đọc truy cập gần nhất & Đọc tiếp có xử lý chương/sách ẩn; Admin Dashboard + CRUD Thể loại/Sách/Chương + Upload magic bytes/URL `https://` + ma trận xuất bản `BR-23` + khóa/mở khóa độc giả; trang 404/500 & thông tin dự án).
- **Sau MVP — Phase 2/3:** Xem [lộ trình SRS](./01-research-and-discovery-srs.md#8-phạm-vi-dự-án-theo-lộ-trình-project-scope--roadmap) để theo dõi các phần đã bổ sung và các hạng mục tiếp theo.
- **Loại bỏ hoàn toàn:** Mọi tính năng thương mại (thanh toán, quảng cáo, gói trả phí).

### 1.3. Nguyên tắc làm việc
1. **Học sâu & làm chắc:** Ưu tiên hiểu rõ kiến trúc, nghiệp vụ và bảo mật; nếu tuần nào thiếu giờ, **chuyển sang phương án dự phòng 6 tuần** thay vì bỏ qua QA hay bảo mật.
2. **WIP = 1:** Làm dứt điểm từng `PB` đạt DoD trước khi mở `PB` tiếp theo.

---

## 2. Phân rã công việc (WBS) và phụ thuộc

| Mã WBS | Nhóm công việc / Nhiệm vụ chính | Đầu ra chính & Phụ thuộc |
|---|---|---|
| **WBS-01** | Hoàn thiện SRS v1.2 (Bước 1) và PMP v1.2 (Bước 2). | `01-srs.md`, `02-pmp.md` *(Đã hoàn thành)*. |
| **WBS-02** | **Bước 3:** Sitemap User/Admin, cấu trúc URL SEO, User Flow (Guest/Reader/Admin), Wireframe các màn hình cốt lõi. | Tài liệu IA, Sitemap, Flow, Wireframe *(Cần WBS-01)*. |
| **WBS-03** | **Bước 4:** Design System (Light/Dark WCAG AA, typography văn học), UI User/Admin, Responsive Mobile-First. | Design System & bản thiết kế UI *(Cần WBS-02)*. |
| **WBS-04** | **Bước 5:** Chuẩn bị nội dung mẫu hợp pháp (12 thể loại văn học, 10–15 sách VI & EN tự tạo/Public Domain ghi rõ nguồn, ảnh bìa hợp lệ, trang thông tin dự án). | Bộ nội dung mẫu sạch *(Song hành WBS-02 → WBS-05)*. |
| **WBS-05** | **Bước 6:** Chốt Tech Stack, ERD & Migration, API Contract, thiết kế Auth/RBAC & Storage; khởi tạo Git, môi trường Dev và **Script Seed (cả bộ Demo + bộ Stress-test 100 sách / 200 chương)**. | Kiến trúc kỹ thuật, ERD, API spec, repo + DB có sẵn dữ liệu seed *(Cần WBS-02, phối hợp WBS-03 & WBS-04)*. |
| **WBS-06** | **Bước 7A (Nền tảng & Admin):** Auth/RBAC + thu hồi phiên khi khóa/đổi mật khẩu (`BR-14`); CRUD Thể loại, Sách, ảnh bìa (magic bytes/URL), Chương, ma trận xuất bản (`BR-23`), `latest_chapter_at` (`BR-19`), khóa độc giả, Dashboard. | Luồng Auth + Admin Panel hoàn chỉnh (`FR-03, 06–12`) *(Cần WBS-05)*. |
| **WBS-07** | **Bước 7B (Luồng Guest & Đọc sách):** Trang chủ phân trang, tìm kiếm + lọc thể loại kết hợp, chi tiết & mục lục phân trang, trang đọc Plain text chống XSS, trước/sau, chọn nhanh, cỡ chữ & Sáng/Tối (`localStorage`). | Luồng Guest khám phá & đọc sách hoàn chỉnh (`FR-01, 02`) *(Cần WBS-05; tích hợp dữ liệu từ WBS-06)*. |
| **WBS-08** | **Bước 7C (Luồng Reader & Hệ thống):** Hồ sơ cơ bản, đổi mật khẩu, Tủ sách Bookmark chống trùng, Lịch sử truy cập gần nhất & Đọc tiếp (kèm xử lý chương/sách ẩn `BR-22`), xem/xóa lịch sử; trang 404/500, loading/empty state. | Luồng Reader & trang hệ thống hoàn chỉnh (`FR-03–05, 13`) *(Cần WBS-06, WBS-07)*. |
| **WBS-09** | **Bước 8–9 (QA & Tự nghiệm thu UAT):** Chạy toàn bộ bộ kiểm thử `T01–T22`, sửa lỗi & regression, kiểm tra Responsive/WCAG/Lighthouse/Backup-Restore, đối chiếu `AC-01 → AC-12`. | Báo cáo QA, kết quả Test & UAT *(Chạy liên tục ở WBS-06..08, tổng kiểm sau WBS-08)*. |
| **WBS-10** | **Bước 10–11 (Triển khai & Lưu trữ):** Cấu hình môi trường deploy demo/production (HTTPS, biến môi trường), migration, smoke test, `robots.txt`/`sitemap.xml`, hoàn thiện `README.md` & hướng dẫn vận hành/rollback. | Website chạy thực tế + bộ tài liệu dự án hoàn chỉnh *(Cần WBS-09)*. |
| **WBS-11** | **Bước 12 (Bảo trì & Nâng cấp học tập):** Rà soát lỗi, cập nhật bảo mật, theo dõi trải nghiệm và triển khai thêm Phase 2 nếu muốn mở rộng. | Nhật ký bảo trì & backlog Phase 2 *(Sau WBS-10)*. |

---

## 3. Product Backlog, Phân rã chi tiết và Ước lượng giờ

### 3.1. Bảng Product Backlog tổng hợp (Tổng MVP: **63–74 giờ tập trung**)

| Mã PB | Nhóm chức năng / Liên kết SRS | Ưu tiên | Ước lượng (giờ) |
|---|---|---|---|
| **PB-00** | Chuẩn bị thiết kế, nội dung, kiến trúc & nền tảng *(chi tiết 12 subtask ở Mục 3.2)* | **M** | 14–16h |
| **PB-01** | Auth (Đăng ký/Đăng nhập/Đăng xuất), RBAC, kiểm tra khóa tài khoản & thu hồi phiên (`FR-03`, `BR-02, 14`) | **M** | 4–5h |
| **PB-02** | Admin CRUD Thể loại & chặn xóa thể loại đang dùng (`FR-08`, `BR-15`) | **M** | 2h |
| **PB-03** | Admin CRUD Sách (`author_name`, VI/EN, thể loại, tiến độ, `is_featured`), ảnh bìa Upload magic bytes + URL `https://` (`FR-06, 11`, `BR-20`) | **M** | 5–6h |
| **PB-04** | Admin CRUD Chương (Plain text, chống trùng thứ tự, sắp xếp), ma trận xuất bản & `latest_chapter_at` (`FR-07, 10`, `BR-08..10, 19, 23`) | **M** | 4–5h |
| **PB-05** | Admin Quản lý & khóa/mở khóa độc giả + Dashboard thống kê tổng quan (`FR-09, 12`) | **M** | 3h |
| **PB-06** | Trang chủ: sách nổi bật, mới cập nhật (`latest_chapter_at` giảm dần), phân trang (`FR-01`) | **M** | 3–4h |
| **PB-07** | Tìm kiếm tên sách/tác giả (hỗ trợ không phân biệt hoa/thường, có/không dấu) kết hợp lọc Thể loại (`FR-01`) | **M** | 3h |
| **PB-08** | Trang chi tiết sách & mục lục chương có phân trang (`FR-01`) | **M** | 3h |
| **PB-09** | Trang đọc 100% chương công bố (Plain text escape XSS), Trước/Sau, chọn nhanh chương (`FR-02`, `BR-01, 11, 20, 23`) | **M** | 4–5h |
| **PB-10** | Cỡ chữ & Sáng/Tối (`localStorage`), tinh chỉnh Responsive Mobile & WCAG 2.2 AA (`FR-02`, `NFR-02, 05`) | **M** | 3h |
| **PB-11** | Hồ sơ cơ bản (đổi tên hiển thị) & Đổi mật khẩu (thu hồi phiên cũ) cho Reader/Admin (`FR-03`, `BR-14`) | **M** | 2–3h |
| **PB-12** | Tủ sách cá nhân (Bookmark): lưu/xem phân trang/bỏ lưu, chống trùng DB (`FR-04`, `BR-04, 17`) | **M** | 3h |
| **PB-13** | Lịch sử đọc: lưu chương truy cập gần nhất (mọi thứ tự), Đọc tiếp + xử lý chương/sách bị ẩn/xóa, xem & xóa lịch sử (`FR-05`, `BR-12, 17, 22`) | **M** | 3–4h |
| **PB-14** | Trang lỗi 404/500, loading/empty state, hộp thoại xác nhận, trang thông tin dự án & SEO kỹ thuật (`FR-13`, `NFR-10`) | **M** | 2–3h |
| **PB-15** | Tổng kiểm thử (`T01–T22`), sửa lỗi, Backup/Restore, Deploy & Tài liệu *(chi tiết 10 subtask ở Mục 3.2)* | **M** | 5–6h |
| **PB-16** | *(Phase 2)* Forgot Password, Author CRUD riêng, bình luận, rating, BXH, Tags, lọc nâng cao, thông báo, báo cáo lỗi, i18n UI, thống kê lượt xem | **W** | — |
| **PB-17** | *(Phase 3)* Gợi ý cá nhân hóa, vai trò Tác giả/Biên tập, đọc offline (PWA), sách nói | **W** | — |
| **TỔNG MVP** | **`PB-00` → `PB-15` (cộng chính xác)** | **M** | **63–74h** |

### 3.2. Phân rã chi tiết 2 gói việc lớn (`PB-00` và `PB-15`)

| Mã con | `PB-00` — Chuẩn bị & Nền tảng (14–16h) | Mã con | `PB-15` — QA & Triển khai (5–6h) |
|---|---|---|---|
| `PB-00.01` | Sitemap User/Admin & cấu trúc URL | `PB-15.01` | Tổng test chức năng chính (`T01–T08`) |
| `PB-00.02` | User Flow (Guest, Reader, Admin) | `PB-15.02` | Test phân quyền, bảo mật & ngoại lệ (`T09–T10, T13–T20`) |
| `PB-00.03` | Wireframe các màn hình cốt lõi | `PB-15.03` | Test Responsive, WCAG AA & trình duyệt (`T11`) |
| `PB-00.04` | Design System (Light/Dark, Typography) | `PB-15.04` | Test hiệu năng (Lighthouse LCP/CLS/TBT), phân trang dài & SEO (`T12, T21`) |
| `PB-00.05` | Thiết kế UI User | `PB-15.05` | Sửa lỗi & kiểm thử hồi quy (Regression) |
| `PB-00.06` | Thiết kế UI Admin | `PB-15.06` | Thực hành Backup & Restore DB (`T12, T22`) |
| `PB-00.07` | Chuẩn bị bộ dữ liệu mẫu hợp pháp (VI/EN) | `PB-15.07` | Tự nghiệm thu UAT theo `AC-01 → AC-12` |
| `PB-00.08` | Chốt Tech Stack & kiến trúc hệ thống | `PB-15.08` | Deploy Production (HTTPS, env, migration) |
| `PB-00.09` | Thiết kế ERD & ràng buộc dữ liệu | `PB-15.09` | Smoke Test sau triển khai |
| `PB-00.10` | Đặc tả API Contract | `PB-15.10` | Hoàn thiện `README.md` & hướng dẫn vận hành |
| `PB-00.11` | Khởi tạo Git, dự án & môi trường `.env` | — | — |
| `PB-00.12` | Viết Migration & Script Seed (Demo + Stress-test) | — | — |

### 3.3. Kiểm tra quỹ giờ thực tế (Tính cả dự phòng 20%)

| Quỹ thời gian bạn có | Tổng giờ (4 tuần) | Quỹ việc chính (80%) | Đánh giá so với **63–74h** | Khuyến nghị lộ trình |
|---|---|---|---|---|
| 15 giờ/tuần | 60h | 48h | Thiếu 15–26h | **Dùng phương án 6 tuần** (~72h quỹ chính) |
| 20 giờ/tuần | 80h | 64h | Vừa khít mức thấp (thiếu ~10h nếu vướng lỗi) | **Chạy 4 tuần**, giữ tuần 5–6 làm vùng đệm |
| 23–25 giờ/tuần | 92–100h | 74–80h | Đủ thoải mái cả mức cao + 20% dự phòng | **Chạy trọn 4 tuần** |

*Lưu ý: Sau khi chốt Tech Stack ở Bước 6 và làm xong lát cắt đầu tiên (`PB-01`), sẽ cập nhật lại ước lượng giờ thực tế.*

---

## 4. Tiến độ và Mốc kiểm soát

### 4.1. Kịch bản Mục tiêu chính — 4 Tuần (khi có ≥ 20–23h/tuần)

| Nhóm công việc | Tuần 1 | Tuần 2 | Tuần 3 | Tuần 4 |
|---|---|---|---|---|
| Thiết kế IA/UI, Nội dung mẫu, Kiến trúc, Seed (`PB-00`: 14–16h) | `████████` | | | |
| Auth/RBAC & Admin Panel (`PB-01..05`: 18–21h — *tuần nặng nhất*) | | `████████` | | |
| Luồng Guest: Khám phá, Chi tiết, Đọc sách (`PB-06..10`: 16–18h) | | | `████████` | |
| Luồng Reader, Hệ thống, QA, Backup & Deploy (`PB-11..15`: 15–19h) | | | | `████████` |

- **Mốc Tuần 1:** Xong IA/UI, Kiến trúc, ERD/API, Repo + DB đã seed đủ dữ liệu Demo & Stress-test.
- **Mốc Tuần 2:** Đăng nhập Admin, CRUD đầy đủ, xuất bản đúng ma trận `BR-23`, khóa user thu hồi phiên (`AC-07..10`).
- **Mốc Tuần 3:** Guest khám phá, tìm/lọc, đọc 100% chương mượt trên Mobile & Desktop (`AC-01..03`).
- **Mốc Tuần 4:** Reader hoàn chỉnh (`AC-04..06`), đạt 100% `T01–T22`, Backup/Restore xong, Deploy HTTPS chạy ổn định (`AC-11..12`).

### 4.2. Kịch bản Dự phòng — 6 Tuần (khi làm ~13–15h/tuần hoặc vừa học công nghệ mới)

| Tuần | Mục tiêu chính |
|---|---|
| **Tuần 1** | Sitemap, User Flow, Wireframe, Design System & UI (`PB-00.01 → 00.06`). |
| **Tuần 2** | Nội dung mẫu, Tech Stack, ERD, API, Init Repo, Seed Script & Auth cơ bản (`PB-00.07 → 00.12`, `PB-01`). |
| **Tuần 3** | Toàn bộ Admin Panel (`PB-02 → PB-05`) & test riêng Admin. |
| **Tuần 4** | Luồng Guest khám phá & trải nghiệm đọc (`PB-06 → PB-10`). |
| **Tuần 5** | Luồng Reader & trang hệ thống (`PB-11 → PB-14`). |
| **Tuần 6** | Tổng kiểm thử `T01–T22`, sửa lỗi, Backup/Restore, UAT & Deploy (`PB-15`). |

---

## 5. Quản lý công việc cá nhân (Kanban & Nhật ký)

### 5.1. Luồng trạng thái Kanban (đã hiệu chỉnh)
- **Luồng tuyến tính chính:** `Backlog` → `To Do` → `In Progress (WIP = 1)` → `Review / Testing` → `Done`
- **Trạng thái ngoại lệ:** `Blocked` *(không phải bước bắt buộc; khi bị chặn thì chuyển tạm sang `Blocked`, ghi rõ nguyên nhân & cách gỡ, xong quay lại trạng thái phù hợp)*.

### 5.2. Mẫu nhật ký tuần
| Tuần | Mã PB hoàn thành | Giờ kế hoạch / thực tế | Vướng mắc / Kiến thức rút ra | Điều chỉnh tuần sau |
|---|---|---|---|---|
| Tuần 1 | … | … / … | … | … |
| Tuần 2 | … | … / … | … | … |
| Tuần 3 | … | … / … | … | … |
| Tuần 4 | … | … / … | … | … |

---

## 6. Quản trị rủi ro (Risk Register)

Thang điểm: **P** = Khả năng (1–5), **I** = Ảnh hưởng (1–5), **Điểm = P × I**.

| Mã | Rủi ro | P×I | Biện pháp giảm thiểu & xử lý |
|---|---|---|---|
| **R01** | Thiếu thời gian trong khung 4 tuần (đặc biệt Tuần 2) | 4×4=16 | Chia nhỏ `PB-00`/`PB-15`, xếp 80% năng lực; kích hoạt vùng đệm 6 tuần nếu cần thay vì cắt QA/bảo mật. |
| **R02** | Phình phạm vi (thêm tính năng Phase 2 giữa chừng) | 4×4=16 | Khóa bảng `PB-00..15`; mọi ý tưởng mới đưa vào `PB-16` qua Change Log. |
| **R03** | Solo Dev tự code tự thấy đúng, sót lỗi ngoại lệ | 4×4=16 | Tách phiên test riêng, chạy đủ `T01–T22`, dùng seed stress-test; AI review diff nhưng chỉ chốt khi test chạy Pass. |
| **R04** | Mất mã nguồn hoặc hỏng DB | 2×5=10 | Push Git đều đặn; backup DB trước mỗi lần đổi schema/deploy và thử restore. |
| **R05** | Vượt quyền, lộ dữ liệu, user bị khóa/đổi mật khẩu vẫn giữ phiên cũ | 3×5=15 | Kiểm tra Auth + RBAC + trạng thái `active` + `token_version`/session ở server (`BR-14`); test `T09, T17, T18`. |
| **R06** | Nhầm lẫn bản quyền nguồn sách/bản dịch/ảnh mẫu | 2×4=8 | Chỉ dùng tác phẩm tự biên soạn/Public Domain sạch (kiểm tra riêng bản dịch & giấy phép ảnh), ghi rõ nguồn trong seed. |
| **R07** | Schema DB/API thiết kế thiếu cột cho quy tắc mới (`first_published_at`, `latest_chapter_at`) | 3×4=12 | Rà soát kỹ ERD theo toàn bộ `BR-01 → BR-23` ở Bước 6 trước khi code. |
| **R08** | Tải chậm khi danh sách dài hoặc sách nhiều chương | 3×4=12 | Phân trang sách & mục lục, đánh index DB, test sớm bằng bộ seed 100 sách / 200 chương (`T21`). |
| **R09** | Trải nghiệm đọc kém trên điện thoại | 3×4=12 | Mobile-First cho màn hình đọc, test thực tế trên 360–430px cả Light/Dark mode. |
| **R10** | Hạn mức Free tier (DB ngủ, mất file upload cục bộ trên PaaS) | 3×4=12 | Dùng Object Storage miễn phí cho ảnh bìa upload; kiểm tra hạn mức hạ tầng ở Bước 6. |
| **R11** | Lỗi trùng Bookmark hoặc lỗi khi chương trong lịch sử bị ẩn/xóa | 3×4=12 | `UNIQUE(user_id, book_id)`, `UPSERT` lịch sử theo chương truy cập gần nhất, kiểm tra tồn tại & trạng thái công khai khi mở "Đọc tiếp" (`T15, T16`). |
| **R12** | XSS trong nội dung chương, file ảnh giả mạo, SSRF từ URL ảnh | 3×5=15 | Escape Plain text; kiểm tra magic bytes file ảnh upload; hiển thị trực tiếp URL `https://` phía client (không server-fetch) (`T10, T19`). |

---

## 7. Quản lý thay đổi, DoR và DoD

### 7.1. Change Log tinh gọn
Mọi thay đổi yêu cầu trong lúc làm đều ghi 1 dòng vào bảng dưới đây trước khi sửa code:
| Mã / Ngày | Thay đổi & Lý do | Ảnh hưởng (FR/BR/DB/Giờ) | Quyết định | Cập nhật & Retest |
|---|---|---|---|---|
| `CR-01` / 2026-12-01 | Lược bỏ hạng mục thương mại; cập nhật BR-12, 19, 22, 23, bảo mật ảnh/phiên & bổ sung phương án 6 tuần dự phòng | SRS v1.2, PMP v1.2, T12, T14–T22 | Chấp nhận & cập nhật | Đã đồng bộ v1.2 |

### 7.2. Definition of Ready (DoR)
- [ ] Gắn rõ mã `PB`, liên kết `FR/BR/NFR` và `AC`.
- [ ] Có Wireframe/UI và hợp đồng DB/API tương ứng.
- [ ] Xác định phụ thuộc, ước lượng giờ và không bị `Blocked`.

### 7.3. Definition of Done (DoD)
- [ ] Hoàn thành đủ luồng UI, API và Database theo đặc tả.
- [ ] Đã commit Git, tự review diff (kèm AI review), không lộ `.env`/secrets.
- [ ] Đã chạy test thực tế (cả happy path và ngoại lệ/trái phép) có kết quả Pass.
- [ ] Đã kiểm tra phân quyền server-side, chống XSS/SQLi/file hợp lệ (nếu liên quan).
- [ ] Đã kiểm tra Responsive (Mobile + Desktop) và độ tương phản Light/Dark (nếu có UI).
- [ ] Không gây lỗi hồi quy ở chức năng liên quan; cập nhật tài liệu nếu có thay đổi.

---

## 8. Kế hoạch chất lượng và Kiểm thử (QA Plan — `T01` → `T22`)

### 8.1. Bộ kịch bản kiểm thử cốt lõi và ngoại lệ

| Mã | Kịch bản kiểm thử trọng tâm | Liên kết | Kết quả mong đợi |
|---|---|---|---|
| **T01** | Guest xem trang chủ, tìm tên sách/tác giả (hoa/thường, có/không dấu), kết hợp lọc thể loại, phân trang | `AC-01` | Trả đúng sách `Đã công bố`, thứ tự `latest_chapter_at` giảm dần, phân trang chuẩn. |
| **T02** | Xem chi tiết sách, mục lục tăng dần, đọc 100% chương công bố, Trước/Sau, chọn nhanh | `AC-02` | Đúng thứ tự chương công bố; bỏ qua Nháp/Ẩn; URL trực tiếp chương Nháp/Ẩn trả 404/403. |
| **T03** | Đổi cỡ chữ, Sáng/Tối rồi tải lại trang | `AC-03` | Ghi nhớ chính xác trên trình duyệt (`localStorage`). |
| **T04** | Đăng ký (email trùng, mật khẩu < 8 ký tự hoặc quá yếu), đăng nhập sai/đúng, đăng xuất | `AC-04` | Chặn dữ liệu không hợp lệ; rate limit thử sai; đăng xuất hủy phiên đúng. |
| **T05** | Reader sửa tên hiển thị; thêm/xem/bỏ lưu Bookmark và thử lưu trùng | `AC-04, 05` | Cập nhật đúng; không tạo Bookmark trùng; chỉ thao tác dữ liệu của mình. |
| **T06** | Reader đọc nhiều sách, đăng xuất/đăng nhập lại, bấm Đọc tiếp, xem & xóa lịch sử | `AC-06` | Khôi phục đúng chương gần nhất từng sách; xóa lịch sử thành công. |
| **T07** | Admin CRUD Thể loại, Sách (VI/EN, `is_featured`, upload ảnh & URL `https://`), Chương | `AC-07` | Lưu/hiển thị đúng; chặn xóa thể loại đang dùng (`BR-15`); ẩn/xóa sách xử lý tham chiếu an toàn (`BR-16`). |
| **T08** | Admin tạo trùng thứ tự chương; chuyển Nháp ↔ Công bố ↔ Ẩn; kiểm tra `latest_chapter_at` | `AC-07, 08` | Chặn trùng thứ tự; không công bố sách 0 chương; sửa chính tả/công bố lại không đẩy sai `latest_chapter_at`; ẩn chương mới nhất tính lại đúng (`BR-19, 23`). |
| **T09** | Guest/Reader gọi API/route Admin hoặc truy cập tủ sách/lịch sử của Reader khác | `AC-11` | Backend trả 401/403; tuyệt đối không lộ dữ liệu. |
| **T10** | Nhập payload XSS (`<script>alert(1)</script>`) vào sách/chương; kiểm tra SQL Injection cơ bản | `AC-03, 11` | Hiển thị dạng văn bản thuần (không chạy script); truy vấn tham số hóa không lỗi/lộ DB. |
| **T11** | Kiểm tra Responsive Mobile (360–430px) & Desktop, bàn phím/focus, WCAG AA Light/Dark, đa trình duyệt | `AC-11` | Bố cục ổn định, tương phản ≥ 4.5:1, dùng được bằng bàn phím. |
| **T12** | **Hiệu năng & SEO & Backup:** Đo Lighthouse (**LCP ≤ 2,5s, CLS ≤ 0,1, TBT tốt**), kiểm tra tương tác thực tế (INP mục tiêu ≤ 200ms), URL slug, `noindex` trang Admin/cá nhân, thử Backup & Restore | `AC-11, 12` | Đạt ngưỡng phòng thí nghiệm (không dùng TBT thay cho INP); SEO đúng; khôi phục DB thành công. |
| **T13** | Dashboard Admin khớp số liệu DB; Admin khóa tài khoản Reader đang mở phiên → mở khóa lại | `AC-09, 10` | Số liệu khớp thực tế; phiên bị khóa bị từ chối ngay (`BR-14`); mở khóa xong đăng nhập bình thường. |
| **T14** | *(Ngoại lệ)* **Sách Đã ẩn nhưng chương Đã công bố:** truy cập trực tiếp URL chương & gọi API chương | `AC-02`, `BR-23` | Bị chặn hoàn toàn (404/403); không lộ nội dung chương. |
| **T15** | *(Ngoại lệ)* **Chương (hoặc sách) trong lịch sử đọc bị Admin ẩn/xóa:** Reader bấm "Đọc tiếp" | `AC-06`, `BR-22` | Không trả nội dung ẩn; báo rõ và điều hướng an toàn về chi tiết sách (hoặc tủ sách/danh sách). |
| **T16** | *(Ngoại lệ)* **Quay lại chương nhỏ hơn:** Reader đang ở chương 10, mở lại chương 5 rồi bấm "Đọc tiếp" | `AC-06`, `BR-12` | Lịch sử cập nhật thành chương 5; "Đọc tiếp" mở đúng chương 5. |
| **T17** | *(Ngoại lệ)* **Đổi mật khẩu với nhiều phiên:** đăng nhập 2 trình duyệt, đổi mật khẩu ở trình duyệt 1 | `AC-04`, `BR-14` | Phiên ở trình duyệt 2 bị thu hồi/từ chối ở request kế tiếp. |
| **T18** | *(Ngoại lệ)* **Bảo mật phiên & CSRF:** kiểm tra cờ cookie (`HttpOnly, Secure, SameSite`) & bảo vệ CSRF (nếu dùng cookie) | `AC-11`, `NFR-03` | Cookie cấu hình đúng chuẩn; yêu cầu giả mạo cross-site bị chặn. |
| **T19** | *(Ngoại lệ)* **Bảo mật ảnh bìa:** upload file đổi đuôi `.jpg` nhưng nội dung là text/script; upload > 2MB; dán URL hỏng hoặc non-HTTPS | `AC-07`, `FR-11` | Magic bytes từ chối file giả; chặn file quá dung lượng; URL lỗi hiển thị ảnh fallback, server không fetch URL ngoài. |
| **T20** | *(Ngoại lệ)* **Dữ liệu rỗng & lỗi hệ thống:** trang 404, mô phỏng lỗi 500/mất mạng, từ khóa không có kết quả, sách/tủ sách rỗng, xác nhận trước khi xóa | `AC-11`, `FR-13` | Hiển thị đúng UI loading, empty state, thông báo lỗi thân thiện và hộp thoại xác nhận. |
| **T21** | *(Ngoại lệ)* **Stress-test phân trang:** nạp seed 100 sách và 1 sách 200 chương | `AC-01, 02, 12` | Phân trang sách và mục lục mượt, không trùng/mất bản ghi, không sập UI. |
| **T22** | *(Ngoại lệ)* **Migration & Khôi phục:** chạy migration tiến trên DB thử nghiệm, sau đó phục hồi bản sao lưu trước migration vào DB đích trống | `AC-12`, `NFR-11` | Kiểm tra schema và số dòng trên DB khôi phục, rồi chạy thử bản ứng dụng tương thích. [Quy trình khôi phục](./production-runbook.md#khôi-phục-bản-ổn-định). |

### 8.2. Ma trận truy vết gọn (RTM — Requirements Traceability Matrix)
*(Cập nhật cột Trạng thái khi hoàn thành từng `PB` trong quá trình lập trình và kiểm thử).*

| Module SRS | Quy tắc trọng tâm | Backlog | Tiêu chí AC | Kịch bản Test | Trạng thái |
|---|---|---|---|---|---|
| `FR-01` Khám phá & Tìm kiếm | `BR-01, 09, 19, 23` | `PB-06, 07, 08` | `AC-01` | `T01, T02, T21` | Not Started |
| `FR-02` Đọc sách & Tùy chỉnh | `BR-01, 11, 13, 20` | `PB-09, 10` | `AC-02, 03` | `T02, T03, T10, T14` | Not Started |
| `FR-03` Xác thực & Tài khoản | `BR-02, 14, 17` | `PB-01, 11` | `AC-04` | `T04, T05, T09, T17, T18` | Not Started |
| `FR-04` Tủ sách cá nhân | `BR-03, 04, 17` | `PB-12` | `AC-05` | `T05, T09` | Not Started |
| `FR-05` Lịch sử & Đọc tiếp | `BR-03, 12, 17, 22` | `PB-13` | `AC-06` | `T06, T09, T15, T16` | Not Started |
| `FR-06` Quản trị Sách | `BR-05, 06, 16, 18` | `PB-03` | `AC-07` | `T07, T08, T09` | Not Started |
| `FR-07` Quản trị Chương | `BR-07, 08, 18, 20` | `PB-04` | `AC-07, 08` | `T07, T08, T10` | Not Started |
| `FR-08` Quản trị Thể loại | `BR-05, 15, 18` | `PB-02` | `AC-07` | `T07` | Not Started |
| `FR-09` Quản trị Người dùng | `BR-14, 18` | `PB-05` | `AC-09` | `T09, T13` | Not Started |
| `FR-10` Quản lý Xuất bản | `BR-09, 10, 19, 23` | `PB-03, 04` | `AC-08` | `T08, T14, T15` | Not Started |
| `FR-11` Quản lý Ảnh bìa | `BR-20, 21` | `PB-03` | `AC-07` | `T07, T19` | Not Started |
| `FR-12` Dashboard Quản trị | `BR-18` | `PB-05` | `AC-10` | `T13` | Not Started |
| `FR-13` Hệ thống & Thông tin | `NFR-01..12` | `PB-14, 15` | `AC-11, 12` | `T11, T12, T20, T22` | Not Started |

**Điều kiện chất lượng:** Không phát hành khi còn bất kỳ lỗi **Blocker** (vượt quyền, XSS, mất dữ liệu) hoặc **Major** (hỏng luồng đọc/đăng nhập/CRUD).

---

## 9. Môi trường, Git và Triển khai

- **Môi trường:** `Local / Dev` (dữ liệu seed) → `Staging / Preview` (tổng kiểm thử `T01–T22`, bảo vệ khỏi truy cập công khai nếu có thể) → `Production` (HTTPS, biến môi trường riêng, tắt debug).
- **Git tinh gọn:** Nhánh `main` ổn định + `feature/pb-xx-...` hoặc `fix/...`; gắn tag `v1.0.0` khi hoàn tất MVP. Không commit `.env`, file upload tạm hay mật khẩu mặc định.
- **Checklist Go-live (Demo/Production):**
  - [ ] Xác minh hosting, HTTPS, Object Storage ảnh và biến môi trường Production.
  - [ ] Tắt debug công khai; kiểm tra phân quyền, cookie/CSRF và log lỗi.
  - [ ] Chạy migration, tạo tài khoản Admin an toàn, nạp dữ liệu sách mẫu sạch bản quyền.
  - [ ] Backup DB và thử Restore thành công; có hướng dẫn rollback.
  - [ ] Chạy Smoke test toàn bộ luồng chính (Trang chủ, Tìm/Lọc, Đọc chương, Đăng ký/Đăng nhập, Tủ sách/Đọc tiếp, Admin CRUD & Khóa user).
  - [ ] Kiểm tra `robots.txt`, `sitemap.xml`, thẻ `noindex` cho Admin/cá nhân và hoàn thiện `README.md`.

---

## 10. Checklist hoàn thành Bước 2 & Chuyển giai đoạn

- [x] Đồng bộ mục đích học tập & Portfolio phi thương mại với SRS v1.2
- [x] Sửa chính xác tổng ước lượng (**63–74 giờ**), tính rõ quỹ 80% và có phương án **4 tuần mục tiêu / 6 tuần dự phòng**
- [x] Phân rã chi tiết `PB-00` (12 subtask) và `PB-15` (10 subtask)
- [x] Hiệu chỉnh luồng Kanban (`Blocked` là trạng thái ngoại lệ)
- [x] Hoàn thiện bộ kiểm thử `T01–T22` (sửa `T12` về Lighthouse/INP, bổ sung toàn bộ ngoại lệ cốt lõi) và bảng **RTM gọn**
- [x] Cập nhật Risk Register, Change Log (`CR-01`), DoR/DoD và Checklist Go-live

**Trạng thái:** **Hoàn thành Bước 2 (v1.2 Final)** → Sẵn sàng chuyển sang **Bước 3 / 12 — Kiến trúc thông tin và Phác thảo (*Information Architecture & Wireframe*)**.
