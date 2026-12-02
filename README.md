# Library — Website Thư viện & Đọc sách Trực tuyến (MVP 1.0)

Dự án học tập và xây dựng Portfolio **phi thương mại**, hoàn thiện đủ **10 Vertical Slices** theo quy trình **SOP 12 giai đoạn** với mô hình **Solo Developer + AI**.

## Tính năng đã hoàn thiện (MVP 1.0)
- **Khách (Guest — không cần đăng nhập):** Trang chủ (`/`) sách nổi bật & mới cập nhật, kho sách (`/books`) tìm kiếm tiếng Việt không dấu theo tên sách/tác giả kết hợp lọc 12 thể loại & phân trang 12 sách/trang, chi tiết sách (`/books/[bookSlug]`) với mục lục 50 chương/trang, đọc **100% chương công bố** (`/books/[bookSlug]/chapters/[chapterSlug]`) định dạng Plain text chống XSS, chuyển chương Trước/Sau/Chọn nhanh, tùy chỉnh cỡ chữ (`14–30px`) & chế độ Sáng/Tối lưu `localStorage`, các trang thông tin `/about`, `/terms`, `/privacy`, `/credits`, SEO (`robots.txt`, `sitemap.xml` động, `canonical`, `noindex`, HTTP `404` thật trước streaming).
- **Độc giả (Reader):** Đăng ký/Đăng nhập/Đăng xuất (`/register`, `/login`), quản lý hồ sơ (`/account/profile`), đổi mật khẩu thu hồi toàn bộ phiên cũ (`/account/password`, `BR-14`), tủ sách cá nhân chống trùng (`/account/bookshelf`, `BR-04`), lịch sử đọc tự động & nút **Đọc tiếp** an toàn khi chương/sách bị ẩn hoặc xóa (`/account/history`, `BR-12`, `BR-22`).
- **Quản trị viên (Admin):** Cổng đăng nhập riêng (`/admin/login`), Dashboard thống kê trực tiếp (`/admin`), CRUD Thể loại chặn xóa khi đang dùng (`/admin/categories`, `BR-15`), CRUD Sách & xử lý ảnh bìa Upload/HTTPS URL (`/admin/books`, `FR-11`), CRUD Chương + sắp xếp thứ tự 3 bước + ma trận xuất bản `BR-19 / BR-23` (`/admin/books/[id]/chapters`), quản trị & khóa/mở khóa tài khoản độc giả thu hồi phiên tức thì (`/admin/users`, `BR-14`), hồ sơ & đổi mật khẩu Admin (`/admin/profile`, `/admin/password`).

## Bộ công nghệ (Tech Stack)
- **Frontend:** Next.js `15.5.29` (App Router SSR + Thin Proxy `/api/v1/[...path]`) + React 19 + TypeScript + Zod + CSS Modules (`design-tokens.css`, `Be Vietnam Pro` + `Lora`)
- **Backend:** Java 21 LTS + Spring Boot `4.1.3` (Modular Monolith REST API) + Maven Wrapper
- **Database & Migration:** PostgreSQL 16 + Flyway (`V1–V4`, `ddl-auto: validate`) + Spring Data JPA / JdbcTemplate
- **Auth & Bảo mật:** Spring Security 7 + Spring Session JDBC + Argon2id + CSRF + Origin check + `auth_revision` session revocation + DB Rate Limiting (`HMAC-SHA256`)
- **Upload ảnh:** Java ImageIO + TwelveMonkeys (magic bytes, ≤ 2 MiB, ≤ 12 MP, xoay EXIF Orientation `1..8`, re-encode sạch JPEG/PNG) + Local / Cloudinary Storage Adapter
- **Kiểm thử:** JUnit 5, MockMvc, Testcontainers (PostgreSQL 16 thật — 36 test), Node test runner (`node --test` — 36 test)

## Hồ sơ tài liệu quy trình
- **Bước 1 — SRS (v1.2):** [docs/01-research-and-discovery-srs.md](docs/01-research-and-discovery-srs.md)
- **Bước 2 — PMP (v1.2):** [docs/02-project-plan-pmp.md](docs/02-project-plan-pmp.md)
- **Bước 3 — IA, User Flow & Wireframe:** [docs/03-ia-and-user-flow.md](docs/03-ia-and-user-flow.md) · [Wireframe v1.3](docs/prototypes/step3-wireframe-prototype.html)
- **Bước 4 — UI/UX & Design System (v1.2):** [docs/04-ui-ux-design.md](docs/04-ui-ux-design.md) · [design-tokens.css](docs/design/design-tokens.css) · [Hi-fi Prototype & UI Kit](docs/prototypes/step4-hifi-prototype.html)
- **Bước 5 — Content Development:** [docs/05-content-development.md](docs/05-content-development.md) · [content/](content/)
- **Bước 6 — Technical Architecture (v1.3):** [docs/06-technical-architecture.md](docs/06-technical-architecture.md) · [ERD](docs/database-erd.mmd) · [OpenAPI 3.1](docs/openapi.yaml)
- **Bước 8–10 — Báo cáo QA/UAT & Triển khai:** [docs/08-qa-uat-verification-report.md](docs/08-qa-uat-verification-report.md)

## Cấu trúc Monorepo
```text
library/
├── docs/              # Tài liệu thiết kế Bước 1–10, OpenAPI 3.1, ERD, Design Tokens, Prototypes
├── content/           # 5 file JSON dữ liệu mẫu sạch bản quyền & UI Copy
├── backend/           # Spring Boot 4.1.3 REST API, Flyway Migrations V1–V4, CLI Seed, Dockerfile
├── frontend/          # Next.js 15 App Router SSR (32 routes) + Thin Proxy (/api/v1/*)
├── scripts/           # Script PowerShell sao lưu & phục hồi PostgreSQL (backup-db.ps1, restore-db.ps1)
├── storage/uploads/   # Ảnh bìa upload trên môi trường Local (gitignored)
├── compose.yaml       # PostgreSQL 16 local (cổng 5433, DB library & library_stress)
└── .env.example       # Mẫu biến môi trường (không chứa bí mật thật)
```

---

## Khởi chạy nhanh trên máy Local (Windows PowerShell)

### 1. Tạo file biến môi trường cho cả Backend và Frontend
```powershell
Copy-Item .env.example .env
Copy-Item frontend\.env.local.example frontend\.env.local
```
- `compose.yaml` và `application-local.yml` tự động nạp `../.env` (cổng PostgreSQL Docker **`5433`** để tránh trùng cổng `5432` trên Windows).
- `frontend/.env.local` bắt buộc có `BACKEND_URL=http://localhost:8080` để Next.js Thin Proxy chuyển tiếp `/api/v1/*` và SSR gọi sang Spring Boot (nếu thiếu sẽ trả `503`), kèm `PROXY_SHARED_SECRET` khớp với Backend.
- *(Ghi chú IP nguồn cho Rate Limit: trên Vercel (`VERCEL=1`), proxy ưu tiên `X-Vercel-Forwarded-For`; khi tự host ngoài Vercel, header này bị bỏ qua — hãy cấu hình reverse proxy biên như Nginx/Caddy ghi đè `X-Real-IP` bằng `$remote_addr` và loại bỏ/ghi đè `X-Forwarded-For` từ client.)*

### 2. Khởi chạy PostgreSQL 16
```powershell
docker compose up -d --wait
```

### 3. Build Backend, kiểm tra nội dung, nạp dữ liệu mẫu & tạo Admin
```powershell
cd backend
.\mvnw.cmd clean verify

# Kiểm tra dữ liệu mẫu sạch bản quyền (12 thể loại, 12 sách, 36 chương)
java -jar target\library-backend-0.0.1-SNAPSHOT.jar --spring.profiles.active=cli,local --app.command=validate-content

# Nạp dữ liệu demo (idempotent — chạy lại không ghi đè dữ liệu Admin đã sửa)
java -jar target\library-backend-0.0.1-SNAPSHOT.jar --spring.profiles.active=cli,local --app.command=seed-demo

# Tạo tài khoản Admin đầu tiên (xóa biến môi trường sau khi tạo xong)
$env:ADMIN_EMAIL="admin@library.local"
$env:ADMIN_PASSWORD="ChangeMeStrongPass123!"
java -jar target\library-backend-0.0.1-SNAPSHOT.jar --spring.profiles.active=cli,local --app.command=create-admin
Remove-Item Env:ADMIN_EMAIL, Env:ADMIN_PASSWORD
```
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
npm install
npm run dev
```
Sau khi cả 2 đã khởi động, mở trình duyệt tại:
- Trang công khai: `http://localhost:3000` (Kho sách: `/books`, SEO: `/robots.txt`, `/sitemap.xml`)
- Khu vực Độc giả: `http://localhost:3000/register`, `http://localhost:3000/login`
- Khu vực Quản trị: `http://localhost:3000/admin/login`

---

## Kiểm thử tự động
```powershell
# Backend (36 test tích hợp & đơn vị trên PostgreSQL 16 Testcontainers)
cd backend
.\mvnw.cmd clean verify

# Frontend (ESLint, TypeScript, 36 unit test, Production Build 32 routes)
cd frontend
npm run lint
npm run typecheck
npm test
npm run build
```

---

## Sao lưu, Phục hồi & Rollback Database (`NFR-11`)
Luôn sao lưu trước mỗi lần chạy migration mới hoặc triển khai lên Production:
```powershell
# 1. Sao lưu DB local sang file custom .dump trong thư mục backups/ (gitignored)
.\scripts\backup-db.ps1

# 2. Kiểm thử phục hồi an toàn vào DB phụ `library_restore` (tự động chạy DELETE FROM spring_session)
.\scripts\restore-db.ps1 -BackupPath "backups\library-YYYYMMDD-HHMMSS.dump" -TargetDatabase "library_restore" -RecreateDatabase
```
Với PostgreSQL từ xa (như **Neon**), hãy tạo sẵn một **database mới hoàn toàn trống**, truyền `-ConnectionUrl $env:PG_RESTORE_URL` (dùng kết nối trực tiếp, không pooler). Script chạy `pg_restore --single-transaction --exit-on-error` (tự rollback nếu có lỗi), thu hồi toàn bộ `spring_session`, kiểm tra nghiêm ngặt mã thoát và số dòng rồi mới chuyển `SPRING_DATASOURCE_URL` của ứng dụng sang DB đã xác minh. Script từ chối ghi đè trực tiếp lên DB đã có bảng để tránh trạng thái phục hồi dở dang.

---

## Triển khai Cloud (Vercel + Render Docker + Neon + Cloudinary)
1. **Neon (PostgreSQL 16):** Tạo database (`sslmode=require`), dùng direct connection URL để chạy Flyway migration (`spring.flyway.enabled=true` ở bước deploy/CLI), sau đó chạy web app với `SPRING_PROFILES_ACTIVE=prod` (bật cookie `__Host-library_session` `Secure=true`, Hikari pool `max=5`, tắt auto-migrate khi boot).
2. **Cloudinary:** Tạo tài khoản & tách thư mục `CLOUDINARY_FOLDER=library/staging` hoặc `library/prod`; cấu hình `STORAGE_DRIVER=cloudinary`, `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET`.
3. **Render (Backend Docker):** Deploy từ `backend/Dockerfile` (`JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=50.0"`), cấu hình `SPRING_PROFILES_ACTIVE=prod`, `APP_ENV=prod`, `APP_ORIGIN=https://<frontend-domain>`, `RATE_LIMIT_SECRET` (≥ 32 ký tự ngẫu nhiên), `PROXY_SHARED_SECRET` (≥ 32 ký tự ngẫu nhiên khớp Vercel), và health check `/actuator/health`.
4. **Vercel (Frontend Next.js):** Root Directory `frontend`, cấu hình biến môi trường server-side `BACKEND_URL=https://<render-backend-domain>`, `APP_ORIGIN=https://<frontend-domain>`, `PROXY_SHARED_SECRET` (khớp Backend).
5. Hoàn tất các mục Go-live thủ công (Lighthouse, axe-core, kiểm thử HTTPS đa trình duyệt) ghi trong [docs/08-qa-uat-verification-report.md](docs/08-qa-uat-verification-report.md).
