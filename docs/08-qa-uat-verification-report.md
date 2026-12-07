# BÁO CÁO KIỂM THỬ, NGHIỆM THU & SẴN SÀNG TRIỂN KHAI (SLICE 10)
**Dự án:** Website Thư viện & Đọc sách trực tuyến (`library` — MVP 1.0)  
**Giai đoạn:** 08–10 / 12 — QA, UAT, Backup/Restore & Deploy Readiness  
**Ngày kiểm chứng ban đầu:** 2026-12-02\
**Căn cứ:** [01-research-and-discovery-srs.md](./01-research-and-discovery-srs.md) (v1.2), [02-project-plan-pmp.md](./02-project-plan-pmp.md) (v1.2), [06-technical-architecture.md](./06-technical-architecture.md) (v1.3), [openapi.yaml](./openapi.yaml)

---

## Trạng thái theo bản phát hành

| Ngày | Commit và môi trường | Kết quả | Việc còn chờ |
|---|---|---|---|
| 2026-12-07 | `e973260` · GitHub Actions | Frontend đạt lint, typecheck, 45/45 bài test và production build. Backend đạt 35/36. `ContentSeedIntegrationTest.shouldValidateAndSeedDemoIdempotentlyAndCreateAdminSafely` thấy 13 thể loại trong DB, kỳ vọng 12. Commit `e68af42` gặp cùng lỗi. [CI bản phát hành](https://github.com/nnk15/library/actions/runs/47744784059) · [CI commit trước](https://github.com/nnk15/library/actions/runs/47729274396) | Kiểm tra dữ liệu DB của suite seed và chạy lại toàn bộ backend suite. |
| 2026-12-07 | Bản sửa thông báo · Chrome local, dữ liệu API mẫu | Bảng mở dưới chuông và nằm gọn ở các chiều rộng đã thử từ 320 đến 1440 px. Đã thử danh sách cuộn ở cửa sổ thấp, thao tác đánh dấu đã đọc và đóng bằng `Escape`. | Xác minh lại bằng tài khoản thử trên môi trường triển khai. |
| 2026-12-07 | `e973260` · Vercel Production | Vercel báo triển khai thành công. URL yêu cầu Vercel Authentication khi kiểm tra từ môi trường làm việc. [Deployment](https://vercel.com/nnk15/library/22UBqU6eB6BFTASzbwriLYZkLS94) | Kiểm tra giao diện trực tiếp với tài khoản Vercel được cấp quyền. Các hạng mục trình duyệt và hiệu năng nằm ở mục 3. |

## 1. Kết quả kiểm chứng tại mốc 2026-12-02

| Hạng mục | Lệnh thực thi thực tế | Kết quả | Chi tiết |
|---|---|---|---|
| **Backend Build & Test Suite** | `.\mvnw.cmd clean verify` (Java 21 target, Spring Boot 4.1.3, Testcontainers PostgreSQL 16) | **PASS (36/36)** | `0 Failures, 0 Errors, 0 Skipped` trên 12 test class (gồm test race condition đổi mật khẩu đồng thời & giới hạn/đổi thứ tự chương nhẹ không nạp `content`); đóng gói sạch `library-backend-0.0.1-SNAPSHOT.jar`. |
| **Frontend Lint & Typecheck** | `npm run lint` & `npm run typecheck` | **PASS** | `0 ESLint warnings/errors`, `tsc --noEmit` sạch lỗi. |
| **Frontend Unit Tests** | `npm test` (`node --test` trên 9 file test) | **PASS (36/36)** | `api-client`, `api-proxy` (gồm cắt stream > 3 MiB), `auth`, `category`, `book`, `chapter`, `reading-prefs`, `resume-notice` (`BR-22` chuyển trang giữ thông báo), `sitemap-builder` (> 600 sách & fail-loud khi backend `503`). |
| **Frontend Production Build** | `npm run build` (Next.js 15.5.29) | **PASS (32 routes)** | Tự động chạy `sync-assets.mjs`, build đủ 32 route gồm `/robots.txt` và `/sitemap.xml` động. |
| **CLI Content Validator** | `--spring.profiles.active=cli,local --app.command=validate-content` | **PASS** | Xác nhận `12 categories, 12 books, 36 chapters` đạt quy tắc `DV-01..14` và ràng buộc PostgreSQL. |
| **CLI Stress Seed (`T21`)** | `ALLOW_STRESS_SEED=true` trên DB `library_stress` (`seed-demo` + `seed-stress`) | **PASS** | Flyway `V1–V4` chạy mới trong `0.263s`; nạp tổng `112 books`, `12 categories`, `533 chapters` (`stress-001` có đúng `200` chương). |
| **Live Cross-Stack Smoke Test** | Chạy thật Spring Boot JAR (`:8080`) + `next start` (`:3000`) + PostgreSQL 16 (`:5433`) | **PASS (21/21)** | SSR `200` các trang công khai, **HTTP `404` thật** trước streaming cho sách/chương không tồn tại, `robots.txt`, `sitemap.xml` động, `noindex` trên `/books?q=...`, `/admin`, `/account/bookshelf`, và Proxy RBAC `401`. |
| **DB Backup & Restore (`NFR-11`)** | `scripts/backup-db.ps1` → `scripts/restore-db.ps1` (atomic `--single-transaction --exit-on-error` + chốt chặn DB không rỗng) | **PASS** | Backup `39,444 bytes` (`0.62s`), Restore nguyên khối + `DELETE FROM spring_session` + kiểm tra `$LASTEXITCODE` (`2.13s` << ngưỡng `15 phút`), khớp 100% số dòng (`12 books, 12 categories, 36 chapters, 1 user, 0 sessions`) và chặn ghi đè DB không rỗng. |

### Chi tiết 12 Backend Test Classes (`36/36 PASS`)
1. `AdminCompletionIntegrationTest` (`1/1`) — Dashboard khớp DB, tìm/lọc Reader, khóa/mở khóa Reader thu hồi phiên ngay (`BR-14`), chặn tự khóa/tác động Admin, hồ sơ & đổi mật khẩu Admin.
2. `AuthSecurityIntegrationTest` (`9/9`) — Argon2id, CSRF + session rotation, absolute/idle session, cookie flags, `Origin` check, rate limiting, `auth_revision` revocation, `BR-14` lock/password revocation.
3. `BookMediaIntegrationTest` (`4/4`) — Book CRUD, partial PATCH, batch chapter counts, `BR-05/06/07/16/23`, upload magic bytes/12 MP/re-encode/cleanup, external HTTPS URL.
4. `CategoryCrudIntegrationTest` (`5/5`) — Category CRUD, partial PATCH, Unicode NFC/NFD, slug collision, `BR-15` chặn xóa thể loại đang sử dụng.
5. `ChapterPublishingIntegrationTest` (`2/2`) — Plain text NFC/LF ≤ 512 KiB, unique `chapter_number` `409`, giới hạn trần `2.147.483.646` khớp UI, immutable `chapter_slug`, reorder 3 bước nhẹ không nạp `content`, `BR-19` `latest_chapter_at`, `BR-22` `ON DELETE SET NULL`, `BR-23` auto-hide sách khi ẩn/xóa chương công bố cuối.
6. `ContentSeedIntegrationTest` (`3/3`) — `validate-content`, `seed-demo` idempotent, `create-admin` (email `@Email`, mật khẩu yếu, chống leo thang Reader).
7. `LibraryBackendApplicationTests` (`1/1`) — Boot context + `/actuator/health`.
8. `CloudinaryCoverStorageTest` (`1/1`) — Ký `invalidate=true` và retry 3 lần khi xóa ảnh trên Cloudinary gặp lỗi tạm thời.
9. `CoverImageProcessorTest` (`5/5`) — Magic bytes, giới hạn 2 MiB & 12 MP, xoay ảnh EXIF Orientation `1..8`, loại bỏ EXIF/payload.
10. `PersistenceFoundationTest` (`2/2`) — Flyway `V1–V4`, JPA `ddl-auto: validate`, ràng buộc `CHECK`/`UNIQUE`/composite FK PostgreSQL 16.
11. `PublicLibraryIntegrationTest` (`1/1`) — Tìm không dấu `q`, lọc `category`, `sort=latest|featured`, phân trang `12`/`50`, `404` out-of-range, `BR-09/10/11/23` chặn sách/chương Draft/Hidden và điều hướng bỏ qua chương không công khai.
12. `ReaderAccountIntegrationTest` (`2/2`) — Reader profile/password revocation + chống race condition 2 request đổi mật khẩu đồng thời, idempotent bookmark (`201→200`, `BR-04`), history unconditional upsert (`BR-12`), `BR-22` resume (`READY|NOT_STARTED|CHAPTER_UNAVAILABLE|BOOK_UNAVAILABLE`), isolation giữa 2 Reader (`BR-17`).

---

## 2. Ma trận truy vết kịch bản kiểm thử (`T01` → `T22`) & Tiêu chí nghiệm thu (`AC-01` → `AC-12`)

| Mã Test | Tiêu chí AC | Trạng thái | Bằng chứng kiểm chứng |
|---|---|---|---|
| **T01** | `AC-01` | **Verified (Auto + Live)** | `PublicLibraryIntegrationTest` + Live SSR `/`, `/books`, `/api/v1/books` |
| **T02** | `AC-02` | **Verified (Auto + Live)** | `PublicLibraryIntegrationTest` + Live SSR `/books/{slug}`, `/books/{slug}/chapters/{chapterSlug}`, HTTP `404` thật |
| **T03** | `AC-03` | **Verified (Unit)** | `reading-prefs.test.ts` (14–30px step 2px + fallback `localStorage` `EX-25`); cần xác nhận thị giác trên trình duyệt khi UAT |
| **T04** | `AC-04` | **Verified (Auto)** | `AuthSecurityIntegrationTest` + `auth.test.ts` (`BR-02`, rate limit, đăng xuất hủy phiên) |
| **T05** | `AC-04, 05` | **Verified (Auto)** | `ReaderAccountIntegrationTest` (sửa `displayName`, idempotent bookmark `BR-04`, cô lập `BR-17`) |
| **T06** | `AC-06` | **Verified (Auto)** | `ReaderAccountIntegrationTest` (lưu/cập nhật/xóa lịch sử, Resume `READY`) |
| **T07** | `AC-07` | **Verified (Auto)** | `CategoryCrudIntegrationTest`, `BookMediaIntegrationTest`, `ChapterPublishingIntegrationTest` (`BR-15, BR-16`) |
| **T08** | `AC-07, 08` | **Verified (Auto)** | `ChapterPublishingIntegrationTest` (trùng số chương `409`, `BR-19` `latest_chapter_at`, `BR-23` auto-hide) |
| **T09** | `AC-11` | **Verified (Auto + Live)** | `AuthSecurityIntegrationTest`, `ReaderAccountIntegrationTest`, `AdminCompletionIntegrationTest`, Live Proxy `401` |
| **T10** | `AC-03, 11` | **Verified (Auto + Static)** | `ChapterReaderClient.tsx` render text thuần (không `dangerouslySetInnerHTML`); toàn bộ SQL dùng tham số hóa/JPA |
| **T11** | `AC-11` | **Manual Gate (Staging)** | CSS Tokens đạt WCAG AA (`design-tokens.css`), bàn phím/semantic HTML đã thiết kế; **cần chạy audit thủ công đa trình duyệt (360px/Desktop) & axe-core trên Staging** |
| **T12** | `AC-11, 12` | **Partially Verified (SEO + Backup PASS)** | Đã xác nhận `robots.txt`, `sitemap.xml`, `noindex`, HTTP `404` thật & Backup/Restore (`2.30s`); **cần đo Lighthouse (`LCP/CLS/TBT`) & INP trên URL Staging triển khai thật** |
| **T13** | `AC-09, 10` | **Verified (Auto)** | `AdminCompletionIntegrationTest` (Dashboard khớp DB, khóa/mở khóa Reader thu hồi phiên ngay `BR-14`) |
| **T14** | `AC-02` | **Verified (Auto)** | `PublicLibraryIntegrationTest` (sách Hidden có chương Published vẫn trả `404` ở cả API chi tiết & API đọc chương) |
| **T15** | `AC-06` | **Verified (Auto)** | `ReaderAccountIntegrationTest` (`BR-22`: chương bị ẩn/xóa → `CHAPTER_UNAVAILABLE` về chi tiết sách; sách bị ẩn → `BOOK_UNAVAILABLE` về tủ sách) |
| **T16** | `AC-06` | **Verified (Auto)** | `ReaderAccountIntegrationTest` (`BR-12`: mở chương số nhỏ hơn vẫn cập nhật `last_chapter_id` vô điều kiện) |
| **T17** | `AC-04` | **Verified (Auto)** | `AuthSecurityIntegrationTest` & `ReaderAccountIntegrationTest` (`BR-14`: đổi mật khẩu tăng `auth_revision` và thu hồi phiên thứ 2) |
| **T18** | `AC-11` | **Verified (Auto)** | `AuthSecurityIntegrationTest` + `api-proxy.test.ts` (cookie `HttpOnly, SameSite=Lax`, CSRF header, kiểm tra `Origin`, chặn giả mạo header IP) |
| **T19** | `AC-07` | **Verified (Auto)** | `CoverImageProcessorTest`, `BookMediaIntegrationTest`, `book.test.ts`, `api-proxy.test.ts` (magic bytes, > 2 MiB, EXIF, URL `https://` client-only) |
| **T20** | `AC-11` | **Verified (Auto + Live)** | `not-found.tsx`, `error.tsx`, Live HTTP `404` thật, hộp thoại xác nhận xóa/khóa trong UI Admin/Reader |
| **T21** | `AC-01, 02, 12` | **Verified (Local DB)** | `seed-stress` nạp thành công `112 books / 533 chapters` (`stress-001` có `200` chương) trên `library_stress` |
| **T22** | `AC-12` | **Verified (Forward Migration + Restore)** | Flyway `V1–V4` chạy sạch từ schema rỗng trong `0.263s` + `ddl-auto: validate` PASS; chiến lược rollback dùng `scripts/restore-db.ps1` từ bản backup trước migration (Flyway Community không hỗ trợ Undo tự động) |

---

## 3. Hạng mục Go-Live thủ công trước khi mở Staging / Production
Các đầu mục sau phụ thuộc hạ tầng Cloud & trình duyệt người dùng thật nên **không được giả lập là đã chạy**:
1. **Kiểm tra theo từng release.** Dùng [hướng dẫn vận hành production](./production-runbook.md) để đối chiếu cấu hình, xác nhận migration nếu bản phát hành có thay đổi schema và chạy các bước kiểm tra sau deploy.
2. **Kiểm thử trình duyệt và hiệu năng trên URL Staging thật.**
   - Chạy **Lighthouse** (Mobile & Desktop) xác nhận `LCP ≤ 2,5s`, `CLS ≤ 0,1`, theo dõi `TBT` và đo tương tác thực tế `INP ≤ 200ms` (`T12`).
   - Kiểm tra **axe-core** / bàn phím / tương phản Light & Dark mode trên `360px` và Desktop ở Chrome, Edge, Firefox/Safari (`T11`).
   - Với bảng thông báo, đăng nhập và kiểm tra ở màn hình hẹp, màn hình thấp và desktop. Bấm chuông, cuộn tới mục cuối, thử liên kết cuối bảng rồi kiểm tra `Escape` đưa focus về nút chuông. Thử lại khi tiêu đề sách dài và khi gọi API lỗi.
   - Thực hiện 1 lượt kiểm thử giao diện end-to-end (Đăng ký → Đọc chương → Bookmark → Đọc tiếp → Admin upload ảnh bìa Cloudinary → Công bố/Ẩn → Khóa Reader) để xác nhận cookie `__Host-library_session` (`Secure=true`) qua HTTPS thật.
