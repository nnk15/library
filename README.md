# Library — Website Thư viện & Đọc sách Trực tuyến (MVP 1.0)

Dự án học tập và xây dựng Portfolio **phi thương mại**, hoàn thiện đủ **10 Vertical Slices** theo quy trình **SOP 12 giai đoạn** với mô hình **Solo Developer + AI**.

## Tính năng đã hoàn thiện (MVP 1.0)
- **Khách (Guest — không cần đăng nhập):** Trang chủ (`/`) sách nổi bật & mới cập nhật, kho sách (`/books`) tìm kiếm tiếng Việt không dấu theo tên sách/tác giả kết hợp lọc 12 thể loại & phân trang 12 sách/trang, chi tiết sách (`/books/[bookSlug]`) với mục lục 50 chương/trang, đọc **100% chương công bố** (`/books/[bookSlug]/chapters/[chapterSlug]`) định dạng Plain text chống XSS, chuyển chương Trước/Sau/Chọn nhanh, tùy chỉnh cỡ chữ (`14–30px`) & chế độ Sáng/Tối lưu `localStorage`, các trang thông tin `/about`, `/terms`, `/privacy`, `/credits`, SEO (`robots.txt`, `sitemap.xml` động, `canonical`, `noindex`, HTTP `404` thật trước streaming).
- **Độc giả (Reader):** Đăng ký/Đăng nhập/Đăng xuất (`/register`, `/login`), quản lý hồ sơ (`/account/profile`), đổi mật khẩu thu hồi toàn bộ phiên cũ (`/account/password`, `BR-14`), tủ sách cá nhân chống trùng (`/account/bookshelf`, `BR-04`), lịch sử đọc tự động & nút **Đọc tiếp** an toàn khi chương/sách bị ẩn hoặc xóa (`/account/history`, `BR-12`, `BR-22`).
- **Quản trị viên (Admin):** Cổng đăng nhập riêng (`/admin/login`), Dashboard thống kê trực tiếp (`/admin`), CRUD Thể loại chặn xóa khi đang dùng (`/admin/categories`, `BR-15`), CRUD Sách & xử lý ảnh bìa Upload/HTTPS URL (`/admin/books`, `FR-11`), CRUD Chương + sắp xếp thứ tự 3 bước + ma trận xuất bản `BR-19 / BR-23` (`/admin/books/[id]/chapters`), quản trị & khóa/mở khóa tài khoản độc giả thu hồi phiên tức thì (`/admin/users`, `BR-14`), hồ sơ & đổi mật khẩu Admin (`/admin/profile`, `/admin/password`).

Các bản cập nhật sau MVP bổ sung danh mục và hồ sơ tác giả (`/authors`, `/authors/[authorSlug]`), Top sách trên trang chủ desktop, chuông sách mới cập nhật cho tài khoản đã đăng nhập và gợi ý ảnh bìa từ Open Library trong trang quản trị. Xem hành vi hiện tại trong [sitemap và luồng người dùng](docs/03-ia-and-user-flow.md).

## Bộ công nghệ (Tech Stack)
- **Frontend:** Next.js `15.5.29` (App Router SSR + Thin Proxy `/api/v1/[...path]`) + React 19 + TypeScript + Zod + CSS Modules (`design-tokens.css`, `Be Vietnam Pro` + `Lora`)
- **Backend:** Java 21 LTS + Spring Boot `4.1.3` (Modular Monolith REST API) + Maven Wrapper
- **Database & Migration:** PostgreSQL 16 + Flyway (`V1–V4`, `ddl-auto: validate`) + Spring Data JPA / JdbcTemplate
- **Auth & Bảo mật:** Spring Security 7 + Spring Session JDBC + Argon2id + CSRF + Origin check + `auth_revision` session revocation + DB Rate Limiting (`HMAC-SHA256`)
- **Upload ảnh:** Java ImageIO + TwelveMonkeys (magic bytes, ≤ 2 MiB, ≤ 12 MP, xoay EXIF Orientation `1..8`, re-encode sạch JPEG/PNG) + Local / Cloudinary Storage Adapter
- **Kiểm thử:** JUnit 5, MockMvc, Testcontainers (PostgreSQL 16) và Node test runner (`node --test`). Kết quả theo commit nằm trong [báo cáo QA](docs/08-qa-uat-verification-report.md).

## Hồ sơ tài liệu quy trình
- **Bước 1 — SRS (v1.2):** [docs/01-research-and-discovery-srs.md](docs/01-research-and-discovery-srs.md)
- **Bước 2 — PMP (v1.2):** [docs/02-project-plan-pmp.md](docs/02-project-plan-pmp.md)
- **Bước 3 — IA, User Flow & Wireframe:** [docs/03-ia-and-user-flow.md](docs/03-ia-and-user-flow.md) · [Wireframe v1.3](docs/prototypes/step3-wireframe-prototype.html)
- **Bước 4 — UI/UX & Design System (v1.2):** [docs/04-ui-ux-design.md](docs/04-ui-ux-design.md) · [design-tokens.css](docs/design/design-tokens.css) · [Hi-fi Prototype & UI Kit](docs/prototypes/step4-hifi-prototype.html)
- **Bước 5 — Content Development:** [docs/05-content-development.md](docs/05-content-development.md) · [content/](content/)
- **Bước 6 — Technical Architecture (v1.3):** [docs/06-technical-architecture.md](docs/06-technical-architecture.md) · [ERD](docs/database-erd.mmd) · [OpenAPI 3.1](docs/openapi.yaml)
- **Bước 8–10 — Báo cáo QA/UAT & Triển khai:** [docs/08-qa-uat-verification-report.md](docs/08-qa-uat-verification-report.md)
- [Triển khai, kiểm tra và khôi phục production](docs/production-runbook.md)

## Cấu trúc Monorepo
```text
library/
├── docs/              # Tài liệu thiết kế Bước 1–10, OpenAPI 3.1, ERD, Design Tokens, Prototypes
├── content/           # 5 file JSON dữ liệu mẫu sạch bản quyền & UI Copy
├── backend/           # Spring Boot 4.1.3 REST API, Flyway Migrations V1–V4, CLI Seed, Dockerfile
├── frontend/          # Next.js 15 App Router SSR + Thin Proxy (/api/v1/*)
├── scripts/           # Script PowerShell sao lưu & phục hồi PostgreSQL (backup-db.ps1, restore-db.ps1)
├── storage/uploads/   # Ảnh bìa upload trên môi trường Local (gitignored)
├── compose.yaml       # PostgreSQL 16 local (cổng 5433, DB library & library_stress)
└── .env.example       # Mẫu biến môi trường (không chứa bí mật thật)
```

---

## Khởi chạy nhanh trên máy Local (Windows PowerShell)

Chuẩn bị **JDK 21**, **Node.js 22** với bản vá mới nhất và **Docker Desktop** đang chạy với Docker Compose v2. Bắt đầu ở thư mục gốc của repo.

### 1. Tạo file biến môi trường cho cả Backend và Frontend
```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
if (-not (Test-Path frontend\.env.local)) { Copy-Item frontend\.env.local.example frontend\.env.local }
```
- Docker Compose đọc `.env` ở thư mục gốc. Spring Boot với profile `local` đọc cùng tệp qua `../.env` khi chạy từ `backend/`. PostgreSQL mặc định dùng cổng **`5433`** trên máy local.
- `frontend/.env.local` bắt buộc có `BACKEND_URL=http://localhost:8080` để Next.js Thin Proxy chuyển tiếp `/api/v1/*` và SSR gọi sang Spring Boot (nếu thiếu sẽ trả `503`), kèm `PROXY_SHARED_SECRET` khớp với Backend.
- *(Ghi chú IP nguồn cho Rate Limit: trên Vercel (`VERCEL=1`), proxy ưu tiên `X-Vercel-Forwarded-For`; khi tự host ngoài Vercel, header này bị bỏ qua — hãy cấu hình reverse proxy biên như Nginx/Caddy ghi đè `X-Real-IP` bằng `$remote_addr` và loại bỏ/ghi đè `X-Forwarded-For` từ client.)*

### 2. Khởi chạy PostgreSQL 16
```powershell
docker compose up -d --wait
```

### 3. Build Backend, kiểm tra nội dung, nạp dữ liệu mẫu & tạo Admin
```powershell
cd backend
.\mvnw.cmd package -DskipTests
if ($LASTEXITCODE -ne 0) { throw "Backend build thất bại" }

# Kiểm tra dữ liệu mẫu sạch bản quyền (12 thể loại, 12 sách, 36 chương)
java -jar target\library-backend-0.0.1-SNAPSHOT.jar --spring.profiles.active=cli,local --app.command=validate-content
if ($LASTEXITCODE -ne 0) { throw "Kiểm tra nội dung thất bại" }

# Nạp dữ liệu demo (idempotent — chạy lại không ghi đè dữ liệu Admin đã sửa)
java -jar target\library-backend-0.0.1-SNAPSHOT.jar --spring.profiles.active=cli,local --app.command=seed-demo
if ($LASTEXITCODE -ne 0) { throw "Nạp dữ liệu demo thất bại" }

# Tùy chọn để dùng khu vực Admin trên máy local
$admin = Get-Credential -UserName "admin@library.local" -Message "Nhập mật khẩu Admin local"
try {
    $env:ADMIN_EMAIL = $admin.UserName
    $env:ADMIN_PASSWORD = $admin.GetNetworkCredential().Password
    java -jar target\library-backend-0.0.1-SNAPSHOT.jar --spring.profiles.active=cli,local --app.command=create-admin
} finally {
    Remove-Item Env:ADMIN_EMAIL, Env:ADMIN_PASSWORD -ErrorAction SilentlyContinue
    Remove-Variable admin
}
```
Lệnh `package -DskipTests` tạo JAR để chạy local. Dùng [các lệnh kiểm thử đầy đủ](#kiểm-thử-tự-động) để xác minh thay đổi.

*(Tùy chọn nạp bộ stress-test `T21` gồm 100 sách & 1 sách 200 chương chỉ trên DB kiểm thử `library_stress`: đặt `$env:ALLOW_STRESS_SEED="true"` và `$env:SPRING_DATASOURCE_URL="jdbc:postgresql://localhost:5433/library_stress"`, chạy `--app.command=seed-demo` rồi `--app.command=seed-stress`.)*

### 4. Chạy Backend (`http://localhost:8080`) và Frontend (`http://localhost:3000`)
Mở **2 cửa sổ PowerShell riêng**:
```powershell
# Terminal 1 — Backend Spring Boot
cd backend
java -jar target\library-backend-0.0.1-SNAPSHOT.jar --spring.profiles.active=local
```
```powershell
# Terminal 2 — Frontend Next.js
cd frontend
npm ci
npm run dev
```
Sau khi cả 2 đã khởi động, mở trình duyệt tại:
- Trang công khai: `http://localhost:3000` (Kho sách: `/books`, SEO: `/robots.txt`, `/sitemap.xml`)
- Khu vực Độc giả: `http://localhost:3000/register`, `http://localhost:3000/login`
- Khu vực Quản trị: `http://localhost:3000/admin/login`
- Dùng `Invoke-RestMethod http://localhost:3000/api/v1/system/ping` để kiểm tra kết nối qua frontend. Phản hồi có `data.service = library-backend` và `data.status = ok`.

`npm run dev` và `npm run build` dùng `next/font/google` để tải Be Vietnam Pro và Lora khi biên dịch. Nếu bước tải font lỗi, kiểm tra kết nối tới Google Fonts.

---

## Kiểm thử tự động
```powershell
# Terminal 1, từ thư mục gốc. Docker cần chạy cho Testcontainers.
cd backend
.\mvnw.cmd clean verify
```

```powershell
# Terminal 2, từ thư mục gốc.
cd frontend
npm ci
npm run lint
npm run typecheck
npm test
npm run build
```

Xem [kết quả theo commit và lỗi seed hiện biết](docs/08-qa-uat-verification-report.md#trạng-thái-theo-bản-phát-hành).

---

## Sao lưu, Phục hồi & Rollback Database (`NFR-11`)
Dùng các lệnh dưới đây từ thư mục gốc của repo để sao lưu và phục hồi **DB local**.
```powershell
# 1. Sao lưu DB local sang file custom .dump trong thư mục backups/ (gitignored)
.\scripts\backup-db.ps1

# 2. Kiểm thử phục hồi an toàn vào DB phụ `library_restore` (tự động chạy DELETE FROM spring_session)
.\scripts\restore-db.ps1 -BackupPath "backups\library-YYYYMMDD-HHMMSS.dump" -TargetDatabase "library_restore" -RecreateDatabase
```
Với PostgreSQL từ xa như Neon, dùng [quy trình sao lưu và khôi phục production](docs/production-runbook.md).

---

## Triển khai Cloud (Vercel + Render Docker + Neon + Cloudinary)

[Website Library](https://library-nnk15.vercel.app) chạy frontend trên Vercel. Xem [hướng dẫn vận hành production](docs/production-runbook.md) để cấu hình các dịch vụ, chọn commit phát hành, chạy migration, kiểm tra sau deploy và khôi phục khi cần.

### Xác minh email, khôi phục mật khẩu và Google

- Để bật email, cấu hình `AUTH_EMAIL_ENABLED=true`, `AUTH_EMAIL_FROM` và nhóm `SMTP_*` trong [.env.example](.env.example) trên backend. Dùng địa chỉ gửi đã được nhà cung cấp chấp nhận và mật khẩu SMTP của Brevo hoặc Resend. Kiểm tra link xác minh và đặt lại mật khẩu trên môi trường thử nghiệm trước khi bật cho độc giả. [Brevo](https://developers.brevo.com/docs/send-a-transactional-email) · [Resend](https://resend.com/docs/dashboard/domains/introduction)
- Tạo Google OAuth Client loại Web, đăng ký URI callback `<APP_ORIGIN>/api/v1/auth/google/callback` và cấu hình `GOOGLE_CLIENT_ID` và `GOOGLE_CLIENT_SECRET` trên backend. Khi một email đã có tài khoản Library, độc giả mở Hồ sơ để chủ động liên kết Google. [Google OpenID Connect](https://developers.google.com/identity/openid-connect/openid-connect)
- Các thay đổi schema nằm trong migration V5–V9. Chạy theo thứ tự trong runbook trước khi phát hành ứng dụng. Tài khoản cũ vẫn có cửa sổ chuyển tiếp để xác minh, còn đăng ký mới cần xác minh khi email đã bật.
