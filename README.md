# Library — Website Thư viện & Đọc sách Trực tuyến

Dự án học tập và xây dựng Portfolio **phi thương mại**, phát triển theo quy trình **12 giai đoạn (SOP v1.0)** với mô hình **Solo Developer + AI**.

## Bộ công nghệ (Tech Stack)
- **Frontend:** Next.js (App Router) + React + TypeScript + CSS Modules (`design-tokens.css`, `Be Vietnam Pro` + `Lora`)
- **Backend:** Java 21 LTS + Spring Boot 4.1.3 (Modular Monolith REST API) + Maven Wrapper
- **Database & Migration:** PostgreSQL 16 + Flyway + Spring Data JPA / JdbcTemplate
- **Auth & Bảo mật:** Spring Security + Spring Session JDBC + Argon2id + CSRF + Rate Limiting
- **Upload ảnh:** Java ImageIO + TwelveMonkeys (decode JPEG/PNG/WebP → re-encode JPEG/PNG) + Local/Cloudinary Storage
- **Kiểm thử:** JUnit 5, MockMvc, Testcontainers (PostgreSQL thật), Vitest, Playwright, axe-core

## Hồ sơ tài liệu quy trình (Bước 1 → Bước 6)
- **Bước 1 — SRS (v1.2):** [docs/01-research-and-discovery-srs.md](docs/01-research-and-discovery-srs.md)
- **Bước 2 — PMP (v1.2):** [docs/02-project-plan-pmp.md](docs/02-project-plan-pmp.md)
- **Bước 3 — IA, User Flow & Wireframe:** [docs/03-ia-and-user-flow.md](docs/03-ia-and-user-flow.md) · [Wireframe v1.3](docs/prototypes/step3-wireframe-prototype.html)
- **Bước 4 — UI/UX & Design System (v1.2):** [docs/04-ui-ux-design.md](docs/04-ui-ux-design.md) · [design-tokens.css](docs/design/design-tokens.css) · [Hi-fi Prototype & UI Kit](docs/prototypes/step4-hifi-prototype.html)
- **Bước 5 — Content Development:** [docs/05-content-development.md](docs/05-content-development.md) · [content/](content/)
- **Bước 6 — Technical Architecture (v1.3):** [docs/06-technical-architecture.md](docs/06-technical-architecture.md) · [ERD](docs/database-erd.mmd) · [OpenAPI 3.1](docs/openapi.yaml)

## Cấu trúc Monorepo
```text
library/
├── docs/              # Tài liệu thiết kế Bước 1–6, Design Tokens, Prototypes
├── content/           # 5 file JSON dữ liệu mẫu sạch bản quyền & UI Copy
├── backend/           # Spring Boot REST API + Flyway Migrations + CLI Seed
├── frontend/          # Next.js App Router SSR + Thin Proxy (/api/v1/*)
├── storage/uploads/   # Ảnh bìa upload trên môi trường Local (gitignored)
├── compose.yaml       # PostgreSQL 16 local cho dev & test
└── .env.example       # Mẫu biến môi trường (không chứa bí mật thật)
```

## Khởi chạy nhanh trên máy Local
1. Tạo file biến môi trường cho **cả Backend lẫn Frontend**:
   ```powershell
   Copy-Item .env.example .env
   Copy-Item frontend\.env.local.example frontend\.env.local
   ```
   - `compose.yaml` và `application-local.yml` tự động nạp `../.env` (cổng PostgreSQL Docker **`5433`** để tránh trùng cổng `5432` trên Windows).
   - `frontend/.env.local` bắt buộc có `BACKEND_URL=http://localhost:8080` để Next.js Thin Proxy chuyển tiếp `/api/v1/*` sang Spring Boot (nếu thiếu, proxy trả `503`), và `PROXY_SHARED_SECRET` đã khớp sẵn mặc định giữa `.env.example` & `frontend/.env.local.example` cho môi trường local (bắt buộc thay secret ngẫu nhiên ≥ 32 ký tự khi lên Prod).
   - *(Ghi chú triển khai IP nguồn cho Rate Limit: trên Vercel (`VERCEL=1`), proxy ưu tiên `X-Vercel-Forwarded-For` do Vercel Edge gắn; khi tự host ngoài Vercel, header này bị bỏ qua — hãy cấu hình reverse proxy biên như Nginx/Caddy ghi đè `X-Real-IP` bằng `$remote_addr` và loại bỏ/ghi đè `X-Forwarded-For` từ client.)*
2. Khởi chạy PostgreSQL 16 (`library` & `library_stress`):
   ```powershell
   docker compose up -d --wait
   ```
3. Kiểm tra nội dung & nạp dữ liệu mẫu Demo (12 thể loại, 12 sách, 36 chương):
   ```powershell
   cd backend
   .\mvnw.cmd package
   java -jar target\library-backend-0.0.1-SNAPSHOT.jar --spring.profiles.active=cli,local --app.command=validate-content
   java -jar target\library-backend-0.0.1-SNAPSHOT.jar --spring.profiles.active=cli,local --app.command=seed-demo
   ```
   *(Tạo tài khoản Admin an toàn: đặt biến môi trường `ADMIN_EMAIL` & `ADMIN_PASSWORD` rồi chạy `--app.command=create-admin`)*
4. Chạy Backend (`http://localhost:8080`):
   ```powershell
   cd backend
   .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
   ```
5. Chạy Frontend (`http://localhost:3000`):
   ```powershell
   cd frontend
   npm install
   npm run dev
   ```
