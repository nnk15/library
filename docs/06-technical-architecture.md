# TÀI LIỆU THIẾT KẾ KIẾN TRÚC KỸ THUẬT — BƯỚC 6
**Dự án:** Website Thư viện & Đọc sách trực tuyến (`library`)  
**Giai đoạn:** 06 / 12 — Technical Architecture  
**Phiên bản:** 1.3 (Final — Đã áp dụng trọn bộ P0 & P1, sẵn sàng khởi tạo Slice 01)  
**Căn cứ:** [01-research-and-discovery-srs.md](./01-research-and-discovery-srs.md) (v1.2), [02-project-plan-pmp.md](./02-project-plan-pmp.md) (v1.2), [03-ia-and-user-flow.md](./03-ia-and-user-flow.md) (v1.1), [04-ui-ux-design.md](./04-ui-ux-design.md) (v1.2), [05-content-development.md](./05-content-development.md) (v1.0)  
**Đầu ra đi kèm:** [database-erd.mmd](./database-erd.mmd) · [openapi.yaml](./openapi.yaml)  
**Ngày cập nhật:** 2026-12-07

---

## Các bản sửa P0 & P1 đã chốt trong v1.3
1. **[P0] Nhánh Spring Boot còn hỗ trợ OSS:** Chuyển sang **`Java 21 LTS + Spring Boot 4.1.3`** (nhánh 3.5.x đã hết hỗ trợ OSS từ 06/2026) + **`springdoc-openapi 3.2.1`**; khóa và kiểm chứng build thực tế tại **Slice 01.3**.
2. **[P0] Sửa xử lý ảnh WebP (TwelveMonkeys chỉ đọc, không ghi WebP):** Chấp nhận đầu vào `JPEG / PNG / WebP` (≤ 2 MiB, ≤ 12 MP, magic bytes + decode thực sự) → **mã hóa đầu ra sang `JPEG`** (hoặc **`PNG`** nếu ảnh có kênh trong suốt alpha).
3. **[P0] Chốt rõ vòng đời REST Login, Session & CSRF:** Login controller gọi đầy đủ `AuthenticationManager` → `SessionAuthenticationStrategy` (đổi session ID + làm mới CSRF) → `SecurityContextRepository.saveContext()`; client lấy lại `GET /api/v1/auth/csrf` sau login/logout; kiểm soát cả **idle timeout 30 phút** lẫn **absolute timeout 7 ngày**.
4. **[P0] Flyway là nguồn schema duy nhất:** Bắt buộc cấu hình `ddl-auto: validate`, `open-in-view: false`, `spring.session.jdbc.initialize-schema: never`, `spring.sql.init.mode: never`, `spring.flyway.clean-disabled: true`.
5. **[P1] Proxy mỏng, HTTP 404 thật & Đồng bộ tài nguyên:** Quy định chi tiết Route Handler Proxy (Node.js runtime, allowlist headers, `getSetCookie()`, không tự follow redirect, timeout `502/503/504`); kiểm tra công khai trước khi streaming để Next.js trả **HTTP 404 thật**; dùng script tự động `frontend/scripts/sync-assets.mjs` đồng bộ `design-tokens.css` & `pages-and-copy.json`; chia **Slice 01 thành 8 nhiệm vụ nhỏ (`01.1 → 01.8`)** tuân thủ `WIP = 1`.

---

## 1. Bộ công nghệ đã chốt (`PB-00.08`)

Mô hình **Monorepo 2 ứng dụng độc lập**: **Next.js App Router (Frontend SSR/UI)** + **Spring Boot Modular Monolith (Backend REST API)**. Next.js chỉ làm SSR, SEO, UI và thin proxy — **không chứa nghiệp vụ hay truy cập PostgreSQL**.

| Thành phần | Lựa chọn đã chốt | Vai trò |
|---|---|---|
| **Frontend** | Next.js App Router + React + TypeScript | SSR/SEO Public, giao diện Guest/Reader/Admin, thin proxy `/api/v1/*` |
| **Backend** | Java 21 LTS + **Spring Boot 4.1.3** *(xác minh build tại Slice 01.3)* | Spring MVC REST API, Service Layer (`@Transactional`), Business Rules |
| **Build** | Maven Wrapper (`mvnw` / `mvnw.cmd`) | Quản lý dependency theo Spring Boot BOM & build JAR |
| **Database** | PostgreSQL 16+ | Dữ liệu quan hệ, transaction, composite FK `ON DELETE SET NULL (col)`, index |
| **Persistence** | Spring Data JPA / Hibernate (`ddl-auto: validate`, `open-in-view: false`) + JdbcTemplate | ORM chuẩn + SQL tham số hóa (nhớ `flush/clear` khi phối hợp JPA & JDBC) |
| **Migration** | Flyway (`flyway-database-postgresql`, `clean-disabled: true`) | Schema từ các tệp SQL có phiên bản. Mã nguồn `e973260` có `V1–V4`. `V5` đang phát triển. |
| **Auth & Session** | Spring Security + Spring Session JDBC (`initialize-schema: never`) | Server-side session lưu PostgreSQL, cookie `HttpOnly`, thu hồi phiên tức thì |
| **Password Hash** | Argon2id (`Bouncy Castle`) | Băm mật khẩu an toàn |
| **Validation** | Jakarta Bean Validation (BE) + Zod (FE) | Validate DTO đầu vào hai lớp |
| **Image Decoder** | Java ImageIO + TwelveMonkeys (`imageio-jpeg`, `imageio-webp`) | Decode JPEG/PNG/WebP + re-encode sạch sang **JPEG/PNG** |
| **API Contract** | OpenAPI 3.1 ([openapi.yaml](./openapi.yaml)) + **`springdoc-openapi 3.2.1`** | Hợp đồng API chính. Swagger UI được bật sẵn với profile `local`. |
| **UI Styling** | CSS Modules + [design-tokens.css](./design/design-tokens.css) + Lucide Icons | Be Vietnam Pro và Lora qua `next/font/google`, tải khi biên dịch và phục vụ cùng frontend với `font-display: swap`. |
| **Storage ảnh** | Storage Adapter: `local` (Dev) / `Cloudinary` (Staging & Prod) | Lưu ảnh bìa tách khỏi filesystem ephemeral |
| **Testing** | JUnit 5, Mockito, MockMvc, Testcontainers (PostgreSQL thật) và Node test runner | Suite tự động hiện chạy trong CI. Xem [báo cáo QA](./08-qa-uat-verification-report.md) cho E2E, Accessibility và các bước nghiệm thu thủ công. |
| **Deploy (Free tier)** | Vercel (FE) + Render Docker (BE) + Neon (PostgreSQL) + Cloudinary (Ảnh) | Phương án học tập có điều kiện *(kiểm chứng RAM/quota tại Slice 01.8)* |

---

## 2. Kiến trúc hệ thống, Thin Proxy & SSR

### 2.1. Sơ đồ tổng thể
```mermaid
flowchart TB
    Browser["Trình duyệt (Guest / Reader / Admin)\nHTTPS cùng origin"]
    NextFE["Next.js App Router (Frontend · Vercel)\nSSR/SEO (HTTP 404 thật trước streaming)\nThin Proxy (/api/v1/[...path]/route.ts · Node.js runtime)"]
    SpringBE["Spring Boot 4.1.x Modular Monolith (Render Docker)\nSecurityFilterChain (Session, auth_revision, CSRF, RBAC, RateLimit)\n→ REST Controllers (DTO + @Valid)\n→ Services (@Transactional, PESSIMISTIC_WRITE, BR-01..23)\n→ JPA Repositories / JdbcTemplate"]
    PG[("PostgreSQL 16 (Neon / Docker)\n7 bảng nghiệp vụ + 2 bảng Spring Session JDBC + rate_limits")]
    Storage[("Storage Adapter\nLocal uploads/ (Dev) · Cloudinary (Prod)")]

    Browser -->|"HTTPS (Same-Origin Cookie + X-CSRF-TOKEN)"| NextFE
    NextFE -->|"HTTPS tới BACKEND_URL cố định\n(Allowlist headers, multi Set-Cookie, multipart)"| SpringBE
    SpringBE --> PG
    SpringBE --> Storage
```

### 2.2. Quy tắc bắt buộc cho Thin Proxy (`frontend/src/app/api/v1/[...path]/route.ts`)
- **Runtime & Đích:** Chạy `export const runtime = 'nodejs'`; chỉ chuyển tiếp tới `process.env.BACKEND_URL` cố định (kiểm tra đường dẫn hợp lệ, tuyệt đối không proxy URL tùy ý).
- **Allowlist Headers:** Chỉ chuyển tiếp header cần thiết (`cookie`, `content-type`, `x-csrf-token`, `origin`, `accept`, `accept-language`); loại bỏ hop-by-hop headers và mọi header nội bộ giả mạo.
- **Cookie & Set-Cookie:** Bảo toàn đầy đủ nhiều header `Set-Cookie` bằng `upstreamRes.headers.getSetCookie()`.
- **Multipart, Redirect & Timeout:** Giữ nguyên `Content-Type` + boundary cho upload ≤ 3 MiB (nằm dưới giới hạn 4,5 MB của Vercel Functions); dùng `redirect: 'manual'` không tự theo redirect tùy ý; đặt timeout (VD: 15s chuẩn / 30s upload) và trả mã lỗi JSON `502/503/504` thân thiện khi upstream không phản hồi.
- **Cache:** Không cache response xác thực/riêng tư; `cache: 'no-store'` cho dữ liệu công khai cần cập nhật tức thì khi ẩn/xuất bản.

### 2.3. SSR, HTTP 404 thật & Đồng bộ tài nguyên build
- **HTTP 404 thật:** Với trang `/books/[bookSlug]` và `/books/[bookSlug]/chapters/[chapterSlug]`, bắt buộc kiểm tra sách/chương `Published` và gọi `notFound()` **trước khi bắt đầu streaming** để Next.js trả mã HTTP `404` thật (không trả `200` kèm UI 404).
- **Không ghi lịch sử từ `GET`:** Trang đọc chương SSR thuần túy; sau khi hiển thị, Reader gọi `PUT /api/v1/account/history/{bookId}` phía client.
- **Tự động đồng bộ tài nguyên (`frontend/scripts/sync-assets.mjs`):** Nguồn gốc duy nhất nằm tại `docs/design/design-tokens.css` và `content/system/pages-and-copy.json`; script chạy tự động trong `predev` / `prebuild` của `frontend/package.json` để sao chép sạch vào `frontend/src/styles/` & `frontend/src/content/` (tránh sửa tay hai nơi).
- **Danh mục và hồ sơ tác giả** tại `/authors` và `/authors/:authorSlug` ghép sách công khai với hồ sơ biên tập trong `frontend/src/content/authors.json`. SSR lấy tối đa 40 trang × 24 sách. Khi kho vượt giới hạn này, hồ sơ tác giả có thể thiếu sách nằm sau trang 40. [Mã tải danh mục](../frontend/src/lib/authors-server.ts).

---

## 3. Cơ sở dữ liệu — ERD, Ràng buộc, Chỉ mục & Transaction (`PB-00.09`)

Sơ đồ [database-erd.mmd](./database-erd.mmd) có 10 bảng từ `V1–V4` và đánh dấu riêng `book_daily_views` của migration `V5` đang phát triển. `V5` có khóa chính `(book_id, view_date)`, chỉ mục `(view_date, book_id)` và xóa bản đếm khi sách bị xóa. Mỗi hàng lưu tổng lượt mở chi tiết của một sách trong một ngày theo múi giờ Việt Nam. Cập nhật schema và backend trước khi phát hành frontend dùng API xếp hạng mới. [Quy trình triển khai](./production-runbook.md#triển-khai).

### 3.1. Ràng buộc & Chỉ mục bắt buộc (Flyway `V1`–`V3`)
- **Flyway & JPA Config bắt buộc:**
  ```yaml
  spring:
    jpa:
      open-in-view: false
      hibernate:
        ddl-auto: validate
    session:
      timeout: 30m
      jdbc:
        initialize-schema: never
    sql:
      init:
        mode: never
    flyway:
      enabled: true
      clean-disabled: true
  ```
- **Khóa ngoại & toàn vẹn:**
  - `users`: `email` chuẩn hóa trim + lowercase `UNIQUE`, `auth_revision BIGINT NOT NULL DEFAULT 0 CHECK (auth_revision >= 0)`.
  - `book_categories`: `PK(book_id, category_id)`, `book_id ON DELETE CASCADE`, `category_id ON DELETE RESTRICT` (`BR-15`).
  - `bookmarks`: `PK(user_id, book_id)`, `user_id ON DELETE CASCADE`, `book_id ON DELETE CASCADE` (`BR-04`).
  - `chapters`: `book_id ON DELETE CASCADE`, `UNIQUE(book_id, id)`, `UNIQUE(book_id, chapter_number)`, `UNIQUE(book_id, chapter_slug)`, `CHECK(chapter_number > 0)`, `CHECK(publish_status <> 'published' OR (length(trim(content)) > 0 AND first_published_at IS NOT NULL))`.
  - `reading_histories`: `PK(user_id, book_id)`, `user_id/book_id ON DELETE CASCADE`, và khóa ngoại ghép PostgreSQL 16 (`BR-22`):
    ```sql
    ALTER TABLE reading_histories
      ADD CONSTRAINT fk_history_chapter
      FOREIGN KEY (book_id, last_chapter_id)
      REFERENCES chapters (book_id, id)
      ON DELETE SET NULL (last_chapter_id);
    ```
- **Chỉ mục đầy đủ (không trùng PK/UNIQUE):**
  - `users(role, status)`
  - `categories`: `UNIQUE(LOWER(name))`, `UNIQUE(slug)`
  - `books`: `UNIQUE(slug)`, `(publish_status, latest_chapter_at DESC NULLS LAST, id ASC)`, `(publish_status, is_featured, latest_chapter_at DESC NULLS LAST, id ASC)`, `GIN(search_text gin_trgm_ops)`
  - `book_categories(category_id, book_id)`
  - `chapters`: `(book_id, publish_status, chapter_number ASC)`, `(book_id, publish_status, first_published_at DESC)`
  - `bookmarks`: `(user_id, created_at DESC, book_id)`, `(book_id)`
  - `reading_histories`: `(user_id, last_read_at DESC, book_id)`, `(book_id, last_chapter_id)`
  - `rate_limits(reset_at)` + các index chính thức của `spring_session`.

### 3.2. Quy ước Transaction & Phối hợp JPA/JDBC
- Mọi thao tác **thêm/sửa/ẩn/xóa/sắp xếp chương** và **công bố/xóa sách** đều nằm trong `@Transactional` và khóa bản ghi `books` bằng `PESSIMISTIC_WRITE` (`SELECT FOR UPDATE`).
- **Reorder `↑`/`↓`:** Chọn số tạm `MAX(chapter_number) + 1` (kiểm tra tránh integer overflow), thực hiện 3 câu `UPDATE` tuần tự bằng `JdbcTemplate` (giữ nguyên `id` & `chapter_slug`); gọi `entityManager.flush()` trước và `entityManager.clear()` sau khi chạy SQL trực tiếp để tránh Hibernate ghi đè cache cũ.
- **`BR-19` & `BR-23`:** Tính `latest_chapter_at = MAX(first_published_at)` của các chương `published` còn lại (`NULL` nếu rỗng). Nếu sách `published` mất chương `published` cuối cùng → tự động chuyển sang `hidden`.

---

## 4. REST API Contract (`PB-00.10`)

Đặc tả hợp đồng chính tại [openapi.yaml](./openapi.yaml) (`/api/v1`, JSON `camelCase`, `UUID`, ISO 8601 UTC). Profile `local` bật Swagger UI tại `/swagger-ui.html`. Dùng `GET /api/v1/system/ping` để kiểm tra kết nối qua proxy. Hợp đồng đếm lượt xem đi cùng thay đổi `V5` đang phát triển.

---

## 5. Thiết kế Bảo mật (`NFR-03`)

### 5.1. Chính sách mật khẩu, Session & Vòng đời REST Login / CSRF
- **Mật khẩu MVP:** Giữ **8–128 ký tự** (đồng bộ SRS v1.2 `BR-02`), chặn mật khẩu phổ biến dễ đoán + **Argon2id** (`19 MiB, 2 iterations, parallelism 1` — benchmark trên host) + Rate Limit. *(Ghi chú minh bạch: không tuyên bố tuân thủ đầy đủ NIST SP 800-63B-4 vốn khuyến nghị ≥ 15 ký tự cho single-factor).*
- **Vòng đời REST Login (`POST /api/v1/auth/login` & `/auth/admin/login`):**
  1. Client gọi `GET /api/v1/auth/csrf` lấy token.
  2. Client gửi `POST /api/v1/auth/login` kèm cookie + `X-CSRF-TOKEN`.
  3. Controller gọi `AuthenticationManager.authenticate(...)` → kiểm tra `status == active` (và `role == admin` với `/auth/admin/login`) → tạo `SecurityContext` → gọi **`SessionAuthenticationStrategy.onAuthentication(...)`** (đổi session ID chống fixation & làm mới CSRF token) → lưu rõ ràng bằng **`SecurityContextRepository.saveContext(context, request, response)`** và ghi `authCreatedAt` + `authRevision` vào session.
  4. Sau khi login/logout thành công, client gọi lại `GET /api/v1/auth/csrf` để lấy token mới cho các thao tác ghi tiếp theo.
- **Kiểm soát thời hạn & thu hồi phiên (`BR-14`):**
  - Cookie Production: `__Host-library_session` (`HttpOnly, Secure, SameSite=Lax, Path=/`, không Domain); Local HTTP: `library_session` (`Secure=false`).
  - **Idle timeout:** 30 phút (Spring Session) + **Absolute timeout:** tối đa **7 ngày** (filter kiểm tra `authCreatedAt`, hết hạn là hủy phiên trả `401`).
  - Mỗi request bảo vệ kiểm tra DB `status == active` và `session.authRevision == user.auth_revision`. Đổi mật khẩu hoặc khóa tài khoản tăng `auth_revision` trong cùng transaction + xóa toàn bộ session của `principal_name` (UUID).
- **CSRF, Origin, RBAC, XSS, SQLi, Open Redirect & Rate Limit:**
  - Không tắt CSRF cho login, logout hoặc multipart; kiểm tra `Origin` khớp `APP_ORIGIN`.
  - `@EnableMethodSecurity` + `@PreAuthorize` + kiểm tra ownership theo `Principal.id`.
  - Plain text UTF-8 NFC/LF ≤ 512 KiB/chương, React render text thuần (`white-space: pre-wrap`), cấm `dangerouslySetInnerHTML`.
  - `next` validate bằng URL parser cùng origin + allowlist route theo vai trò.
  - Rate limit lưu bảng `rate_limits` (khóa HMAC): login/admin `5 sai/15p`, register `5/giờ`, đổi mật khẩu `5/15p`, upload `10/p`, history `60/p` → `429 + Retry-After`.

### 5.2. Upload ảnh bìa & Chống SSRF (`FR-11`)
| Định dạng đầu vào | Giới hạn | Giải mã (TwelveMonkeys + ImageIO) | Định dạng đầu ra lưu trữ |
|---|---|---|---|
| `JPEG` | ≤ 2 MiB, ≤ 12 MP | Có (magic bytes + decode) | **JPEG** (re-encode sạch metadata) |
| `PNG` | ≤ 2 MiB, ≤ 12 MP | Có (magic bytes + decode) | **PNG** nếu có alpha; **JPEG** nếu không |
| `WebP` | ≤ 2 MiB, ≤ 12 MP | Có (TwelveMonkeys chỉ đọc WebP) | **JPEG** (hoặc **PNG** nếu có alpha) |

- Tên file đầu ra là UUID server sinh; kiểm tra kích thước/MIME/đuôi đầu ra trước khi đẩy Storage.
- Vòng đời an toàn: upload file mới → commit cập nhật DB → xóa ảnh cũ (nếu DB rollback thì dọn ảnh mới).
- URL ảnh `https://` chỉ hiển thị trực tiếp bằng `<img>` phía client (`referrerPolicy="no-referrer"`), **server tuyệt đối không fetch URL ngoài** (chống SSRF).

---

## 6. Hạ tầng, Migration, Seed & Backup (`PB-00.11 → PB-00.12`)

- **Hạ tầng** gồm Vercel (Next.js), Render Docker (Java 21), Neon PostgreSQL và Cloudinary. Ghi riêng số đo lần truy cập đầu sau khi backend ngủ và các lần truy cập tiếp theo. Xem [hướng dẫn vận hành production](./production-runbook.md) cho cấu hình, quy trình phát hành và khôi phục.
- **4 lệnh CLI Java** (profile `cli`, `web-application-type=none`, tách khỏi web startup): `validate-content` (`DV-01..14`), `seed-demo` (idempotent, không ghi đè chỉnh sửa Admin), `seed-stress` (`ALLOW_STRESS_SEED=true` + allowlist DB test, cấm Prod), `create-admin` (không hard-code mật khẩu).
- **Backup & Restore:** `pg_dump --format=custom` / `pg_restore --exit-on-error` vào DB mới kiểm chứng trước Go-live (giữ mục tiêu thực hành phục hồi dữ liệu mẫu < 15 phút như SRS v1.2); sao lưu ảnh tự quản lý trên Cloudinary riêng; thu hồi toàn bộ session sau restore.

---

## 7. Lộ trình Bước 7 — 10 Vertical Slices (Chia nhỏ Slice 01 cho `WIP = 1`)

### Chi tiết Slice 01 — Foundation (8 nhiệm vụ tuần tự)
| Mã | Nhiệm vụ | Đầu ra kiểm chứng (DoD) |
|---|---|---|
| `01.1` | Workspace & Git | Monorepo sạch, `.gitignore`, `.env.example`, `README.md` |
| `01.2` | Database Foundation | `compose.yaml` chạy PostgreSQL 16 local ổn định |
| `01.3` | Spring Boot Foundation | Java 21 + Spring Boot 4.1.3 + Maven Wrapper + `springdoc 3.2.1` + `/actuator/health` build/chạy Pass |
| `01.4` | Flyway & Persistence | `V1–V3` SQL migrations, Entity/Converter/Repository, Testcontainers PostgreSQL Pass |
| `01.5` | Next.js Foundation | App Router + TypeScript + `scripts/sync-assets.mjs` (đồng bộ `design-tokens.css` & `pages-and-copy.json`) |
| `01.6` | API Integration | Thin Proxy `/api/v1/[...path]/route.ts`, Error DTO & kết nối thông FE ↔ BE |
| `01.7` | Content CLI | `validate-content`, `seed-demo`, `seed-stress`, `create-admin` chạy Pass trên DB local |
| `01.8` | Foundation Verification | Build full, Integration test Pass, thử nghiệm Docker RAM 512 MB & cập nhật lại ước lượng giờ PMP |

### Các Slice tiếp theo
- **Slice 02:** Auth & RBAC (`Spring Security`, `Spring Session JDBC`, `auth_revision`, CSRF, Rate Limit, `/login`, `/register`, `/admin/login`)
- **Slice 03:** Category CRUD (`BR-15`)
- **Slice 04:** Book & Media (`TwelveMonkeys` decode → JPEG/PNG encode, URL fallback)
- **Slice 05:** Chapter & Publishing (`PESSIMISTIC_WRITE`, Reorder 3 bước, `BR-19 / BR-22 / BR-23`)
- **Slice 06:** Public Library & SEO (SSR, HTTP 404 thật, tìm không dấu + lọc thể loại, phân trang 12/50)
- **Slice 07:** Reading Experience (Plain text chống XSS, Trước/Sau, cỡ chữ & Dark Mode toàn trang `localStorage`)
- **Slice 08:** Reader Personalization (Hồ sơ, Đổi mật khẩu thu hồi phiên, Tủ sách, Lịch sử & Resume `BR-22`)
- **Slice 09:** Admin Completion (Dashboard tổng quan, Quản lý & Khóa/Mở khóa độc giả `BR-14`)
- **Slice 10:** QA, UAT & Deploy (Bước 8–10: `T01–T22`, Playwright, axe-core, Lighthouse, Backup/Restore, Go-live)

---

## 8. Trạng thái phê duyệt Bước 6 (v1.3)
- **P0 (5/5):** Đã cập nhật đầy đủ vào đặc tả v1.3 *(Spring Boot 4.1.3, springdoc 3.2.1, WebP → JPEG/PNG, vòng đời REST Login/Session/CSRF, Flyway là nguồn schema duy nhất)*.
- **P1 (8/8):** Đã cập nhật đầy đủ vào đặc tả v1.3 *(Thin Proxy, HTTP 404 thật trước streaming, `sync-assets.mjs`, bổ sung Index/Constraints, JPA/JDBC flush-clear, absolute 7-day timeout, ghi chú NIST, Backup DB + Cloudinary)*.
- **P2 (8 mục):** Được thực hiện và ghi bằng chứng chạy thực tế ngay trong **Slice 01 (`01.1 → 01.8`)**.
