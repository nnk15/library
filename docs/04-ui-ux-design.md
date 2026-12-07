# TÀI LIỆU THIẾT KẾ UI/UX & DESIGN SYSTEM — BƯỚC 4
**Dự án:** Website Thư viện & Đọc sách trực tuyến (`library`)  
**Giai đoạn:** 04 / 12 — UI/UX Design & Design System  
**Phiên bản:** 1.2 (Final — Đã phê duyệt, đồng bộ Wireframe v1.3, Hi-fi Prototype & WCAG border `#80877B`)  
**Căn cứ:** [01-research-and-discovery-srs.md](./01-research-and-discovery-srs.md) (v1.2), [02-project-plan-pmp.md](./02-project-plan-pmp.md) (v1.2), [03-ia-and-user-flow.md](./03-ia-and-user-flow.md) (v1.1)  
**Ngày cập nhật:** 2026-12-07

---

## Quyết định thiết kế đã chốt cho Bước 4 (v1.2)
1. **Phong cách hình ảnh:** *Modern Literary / Editorial + Minimalism* (nền giấy ấm + xanh lá trầm cho Light Mode; xám than + xanh xô thơm cho Dark Mode).
2. **Nền tảng nâng cấp Hi-fi:** Nâng cấp trực tiếp từ **Wireframe Prototype v1.3** ([step3-wireframe-prototype.html](./prototypes/step3-wireframe-prototype.html)) giữ trọn mọi bản sửa nghiệp vụ.
3. **Mobile Navigation:** Hiển thị **5 icon kèm nhãn chữ ngắn (10–11px) bên dưới** (`Trang chủ`, `Kho sách`, `Thể loại`, `Nổi bật`, `Lịch sử`), vùng chạm mục tiêu `44px`; Guest bấm `Lịch sử` chuyển `/login?next=/account/history`.
4. **Dark Mode toàn trang & chống chớp sáng:** Ưu tiên giá trị hợp lệ trong `localStorage` → `prefers-color-scheme` → fallback Light; áp dụng thuộc tính `data-theme` trước lần vẽ đầu tiên.
5. **Viền tương tác, Font & CSS:** Nâng `--color-border` Light lên **`#80877B`** (đạt ≥ `3.13:1` trên mọi bề mặt kể cả `--color-surface-alt`), bổ sung token `disabled / focus-ring / z-index`; ưu tiên self-host font **WOFF2 (`font-display: swap`)** khi lập trình ở Bước 7; thống nhất tỷ lệ bìa **`2:3`** và CSS **Mobile-First (`min-width: 640px`, `min-width: 1024px`)**.

---

## 1. Định hướng thẩm mỹ & Trải nghiệm đọc

### 1.1. Phong cách hình ảnh
| Yếu tố | Định hướng |
|---|---|
| **Phong cách** | Modern Literary / Editorial kết hợp Minimalism |
| **Cảm giác** | Thanh lịch, yên tĩnh, tập trung vào chữ; không quảng cáo, không chi tiết nhiễu |
| **Bảng màu** | Light: giấy ấm (`#F5F2EA` / `#FAF5E9`) & xanh lá trầm (`#315C4C`); Dark: xám than (`#191D1B` / `#202522`) & xanh xô thơm (`#A9CBB6`) |
| **Typography** | **Be Vietnam Pro** (Sans-serif) cho UI/Menu/Admin; **Lora** (Serif) cho tiêu đề văn học & nội dung đọc |
| **Admin Panel** | Tối giản, độ tương phản cao, ưu tiên tốc độ nhập liệu và thao tác rõ ràng |

### 1.2. Trang đọc chương (`PUB-08`)
- **Cột văn bản:** `max-width: 680px` (~60–75 ký tự/dòng ở cỡ chữ mặc định).
- **Font:** `Lora, Georgia, serif`; cỡ mặc định **20px (Desktop)** / **18px (Mobile)**; dải chỉnh **14px → 30px** (bước 2px).
- **Giãn dòng & đoạn:** `line-height: 1.85`, khoảng cách đoạn `1.1em`, căn trái (`text-align: start`), `white-space: pre-wrap` + `overflow-wrap: anywhere` để bảo toàn đoạn Plain text.
- **Điều hướng & Tùy chỉnh:** Thanh công cụ gọn gồm `A−`, `A+`, chuyển **Sáng/Tối toàn trang** (lưu `localStorage`, fallback an toàn theo `EX-25`), cụm `← Trước`, chọn nhanh chương, `Mục lục`, `Sau →`.

### 1.3. Phản hồi hệ thống
- **Toast Success/Info/Error:** Hiển thị góc phải (hoặc trên cùng trên Mobile) với `role="status"` / `aria-live="polite"`.
- **Lỗi Form:** Hiển thị trực tiếp dưới trường lỗi bằng chữ + icon (không chỉ đổi màu viền), giữ lại dữ liệu đã nhập.
- **Đang tải / Gửi:** Skeleton giữ khung chống CLS; Loading button tạm vô hiệu hóa chống gửi lặp (Backend vẫn kiểm soát trùng lặp).
- **Hành động nguy hiểm:** Confirm Modal nêu rõ hậu quả (`Ẩn`, `Xóa cứng`, `Khóa độc giả`), hỗ trợ `Escape` và quản lý focus.

---

## 2. Design System & Design Tokens

File token chính thức dùng trực tiếp cho Prototype & Bước 7: [design-tokens.css](./design/design-tokens.css).

### 2.1. Bảng màu đầy đủ (Light & Dark — Đã kiểm chứng toán học WCAG 2.2 AA)

| Vai trò | CSS Variable | Light | Dark |
|---|---|---|---|
| Background | `--color-bg` | `#F5F2EA` | `#191D1B` |
| Surface / Card | `--color-surface` | `#FFFCF5` | `#252B27` |
| Surface phụ | `--color-surface-alt` | `#EFECE2` | `#2E3530` |
| Reading Surface | `--color-reading` | `#FAF5E9` | `#202522` |
| Text Primary | `--color-text` | `#292D29` | `#E9E7DE` |
| Text Secondary | `--color-muted` | `#5E665D` | `#B7BFB4` |
| Border (tương tác ≥ 3:1) | `--color-border` | `#80877B` | `#778277` |
| Border phụ (trang trí) | `--color-border-subtle` | `#D7D2C6` | `#39423D` |
| Primary Accent | `--color-primary` | `#315C4C` | `#A9CBB6` |
| Primary Hover / Active | `--color-primary-hover` / `-active` | `#264C3E` / `#19382C` | `#95BDA5` / `#80AE93` |
| On Primary | `--color-on-primary` | `#FFFFFF` | `#182C22` |
| Success / Success BG | `--color-success` / `-bg` | `#286340` / `#E5F2EA` | `#8DD3A7` / `#1C3527` |
| Warning / Warning BG | `--color-warning` / `-bg` | `#805300` / `#FBF1DA` | `#E8BE73` / `#382C16` |
| Danger / Hover / BG / On Danger | `--color-danger` / `-hover` / `-bg` / `--color-on-danger` | `#A52C35` / `#892129` / `#FBE7E9` / `#FFFFFF` | `#FF9FA4` / `#F4858C` / `#3E1D21` / `#3B0B10` |
| Info / Info BG | `--color-info` / `-bg` | `#245A85` / `#E5F0F9` | `#9BC9F0` / `#1A2F42` |
| Disabled BG / Text | `--color-disabled-bg` / `-text` | `#E5E3DB` / `#5E665D` | `#39423D` / `#B7BFB4` |
| Skeleton | `--color-skeleton` | `#E3DFD4` | `#343D37` |
| Focus Ring | `--color-focus` | `#315C4C` | `#A9CBB6` |

### 2.2. Typography, Spacing, Radius, Icon & Fallback Cover
- **Typography (Mobile-First):** H1 `28px → 36px` (700), H2 `24px → 28px` (600), H3 `18px → 20px` (600), Body UI `14px → 16px` (400), Body Reading `18px → 20px` (400), Button `14px` (500), Small `13px`, Meta `12px`.
- **Spacing scale (4px):** `4, 8, 12, 16, 24, 32, 48, 64px`.
- **Radius & Shadow:** `4 / 8 / 12 / 16px / pill`; bóng nhẹ `0 2px 8px` (`6%` Light / `20–24%` Dark).
- **Icon:** Phong cách Lucide nét mảnh `1.8px` (`16px` inline, `18–20px` nút/nav); vùng chạm mục tiêu **`44×44px`**.
- **Fallback Cover (`2:3`):** Bìa typography dùng chung có khung viền trong thanh lịch, tên sách bằng font *Lora*, tên tác giả, nhãn ngôn ngữ và dấu *LIBRARY* — tự hiển thị khi thiếu ảnh hoặc URL lỗi (`EX-18`).

---

## 3. UI Kit — 22 Component (`CMP-01` → `CMP-22`)

Toàn bộ 22 component được triển khai sống trong tab **UI Kit** của [step4-hifi-prototype.html](./prototypes/step4-hifi-prototype.html) (xem được cả Light & Dark Mode):

- **Tương tác & Biểu mẫu (`CMP-01..08`):** Button (Primary, Secondary, Ghost, Danger + Hover/Active/Focus/Disabled/Loading), Icon Button, Input, Search Bar, Select / Multi-select thể loại, Textarea Plain text, Checkbox, Upload + URL preview ảnh bìa.
- **Hiển thị dữ liệu (`CMP-09..10, 16, 22`):** Book Card (`2:3`, giới hạn tiêu đề 2 dòng + ellipsis, nhãn `VI/EN`), Status Pills phân biệt rõ 3 nhóm (*Tiến độ*, *Xuất bản*, *Tài khoản*), Data Table cuộn ngang độc lập, Fallback Cover.
- **Điều hướng & Phản hồi (`CMP-11..15, 17..21`):** Desktop Header (có nút đổi Light/Dark toàn trang), Mobile Header (5 icon + nhãn chữ ngắn bên dưới), Sidebar Reader/Admin, Breadcrumb, Pagination, Confirm Modal, Toast/Banner, Empty State, Skeleton Loading, Reading Toolbar.

---

## 4. Responsive & Grid System (Mobile-First)

| Breakpoint | Cú pháp CSS | Container Padding | Grid Sách (12 sách/trang) |
|---|---|---|---|
| **Mobile** (`< 640px`) | Mặc định | `16px` | **2 cột** (6 hàng) |
| **Tablet** (`≥ 640px`) | `@media (min-width: 640px)` | `24px` | **3 cột** (4 hàng) |
| **Desktop** (`≥ 1024px`) | `@media (min-width: 1024px)` | `24px` (`max 1200px`) | **4 cột** (3 hàng) |

- **Admin Panel:** Sidebar cố định bên trái trên Desktop; thu gọn thành thanh điều hướng ngang trên Tablet/Mobile; bảng dữ liệu bọc `overflow-x: auto` để không bao giờ gây tràn ngang toàn trang.

### 4.1. Giao diện công khai sau MVP

- **Header desktop** từ `1024px` có ba cụm gồm logo/tìm kiếm, điều hướng chính và tài khoản/chọn giao diện. Trên màn hình nhỏ hơn, thanh điều hướng chính nằm trên hàng riêng. Xem [các mục điều hướng hiện tại](./03-ia-and-user-flow.md#221-global-navigation-header).
- **Top sách** xuất hiện ở sidebar phải của trang chủ từ `1160px`.
- **Bảng thông báo** mở ngay dưới chuông. Dưới `1024px`, bảng căn theo mép phải header và thu theo chiều rộng khả dụng để vẫn nằm trong màn hình khi cụm tài khoản xuống hàng. Danh sách cuộn khi thiếu chiều cao. Nút **Đã đọc** và liên kết **Xem tất cả sách mới cập nhật** nằm ở đầu và chân bảng.
- Bấm **`Escape`** để đóng bảng và đưa focus về nút chuông. Nút chuông hiện có kích thước CSS `32×32px`. Mục tiêu `44×44px` vẫn cần đối chiếu khi kiểm thử vùng chạm. Xem [ca kiểm thử giao diện thông báo](./08-qa-uat-verification-report.md#3-hạng-mục-go-live-thủ-công-trước-khi-mở-staging--production).

<img src="./design/notification-mobile.png" width="363" alt="Bảng thông báo nằm trong màn hình 363 px với nút Đã đọc, năm sách và liên kết Xem tất cả sách mới cập nhật">

Bảng thông báo trên Chrome ở chiều rộng `363px`, chụp từ bản build `e973260` với dữ liệu mẫu.

---

## 5. High-fidelity Interactive Prototype

[Prototype tại mốc thiết kế Bước 4](./prototypes/step4-hifi-prototype.html) gồm 31 màn hình, UI Kit, Light/Dark Mode, 7 tình huống ngoại lệ và bản xem Desktop/Mobile. Mục 4.1 mô tả giao diện công khai đã thay đổi sau mốc này.

---

## 6. Kiểm tra Accessibility (WCAG 2.2 AA — Đã xác minh toán học)

| Cặp màu kiểm tra | Light Mode | Dark Mode | Ngưỡng WCAG AA | Kết quả |
|---|---|---|---|---|
| Chữ chính / Nền đọc | `12.85:1` | `12.56:1` | ≥ `4.5:1` | **Đạt (AAA)** |
| Chữ phụ / Surface | `5.80:1` | `7.65:1` | ≥ `4.5:1` | **Đạt** |
| Chữ phụ / Background | `5.31:1` | `9.02:1` | ≥ `4.5:1` | **Đạt** |
| On Primary / Primary | `7.59:1` | `8.37:1` | ≥ `4.5:1` | **Đạt (AAA)** |
| On Primary / Primary Hover | `9.61:1` | `7.10:1` | ≥ `4.5:1` | **Đạt (AAA)** |
| On Danger / Danger | `6.97:1` | `8.66:1` | ≥ `4.5:1` | **Đạt** |
| Success / Success BG | `6.18:1` | `7.56:1` | ≥ `4.5:1` | **Đạt** |
| Warning / Warning BG | `5.93:1` | `7.82:1` | ≥ `4.5:1` | **Đạt** |
| Danger / Danger BG | `5.88:1` | `7.66:1` | ≥ `4.5:1` | **Đạt** |
| Info / Info BG | `6.32:1` | `7.85:1` | ≥ `4.5:1` | **Đạt** |
| Viền tương tác / Surface | `3.61:1` | `3.61:1` | ≥ `3.0:1` | **Đạt** |
| Viền tương tác / Surface Alt | `3.13:1` | `3.14:1` | ≥ `3.0:1` | **Đạt** |
| Viền tương tác / Background | `3.31:1` | `4.25:1` | ≥ `3.0:1` | **Đạt** |
| Focus Ring / Surface Alt | `6.42:1` | `7.14:1` | ≥ `3.0:1` | **Đạt** |

- Tiêu chí thiết kế `A11Y-01 → A11Y-15` gồm `focus-visible`, nhãn input, `aria-label` cho icon button, `alt` cho ảnh bìa, `Escape` đóng modal/dropdown, tín hiệu bổ sung ngoài màu sắc, `prefers-reduced-motion` và mục tiêu vùng chạm Mobile ≥ `44px`. Bảng trên ghi kết quả các cặp màu; đánh giá toàn giao diện cần kiểm tra bàn phím và trình duyệt theo T11.

---

## 7. Checklist hoàn thành Bước 4 & Bàn giao

- [x] Chốt phong cách *Modern Literary / Editorial* & trải nghiệm đọc chương
- [x] Hoàn thiện & kiểm chứng toán học WCAG 2.2 AA cho toàn bộ Light/Dark Tokens ([design-tokens.css](./design/design-tokens.css))
- [x] Thống nhất Mobile-First CSS Grid, tỷ lệ bìa `2:3`, Mobile Nav (5 icon + chữ ngắn) & Dark Mode toàn trang
- [x] Hoàn thiện **High-fidelity Prototype (31 màn hình) + Live UI Kit (22 component)** ([step4-hifi-prototype.html](./prototypes/step4-hifi-prototype.html))
- [x] Kiểm tra đầy đủ User Flow, 7 trạng thái ngoại lệ, bàn phím & Responsive Desktop/Mobile

**Trạng thái:** **Hoàn thành Bước 4 / 12 (v1.1 Final)** → Sẵn sàng chuyển sang **Bước 5 / 12 — Xây dựng và biên tập nội dung (Content Development)** hoặc song song **Bước 6 / 12 — Thiết kế kiến trúc kỹ thuật (Technical Architecture)**.
