# Vận hành production

Library dùng Vercel cho frontend, Render cho backend Docker, Neon cho PostgreSQL và Cloudinary cho ảnh bìa tải lên. [Website](https://library-nnk15.vercel.app) và [báo cáo theo bản phát hành](./08-qa-uat-verification-report.md#trạng-thái-theo-bản-phát-hành) giúp xác định môi trường và commit cần kiểm tra.

## Cấu hình dịch vụ

| Dịch vụ | Thiết lập |
|---|---|
| Vercel | Root Directory là `frontend`, Production Branch là `main`. Cấu hình biến server-side `BACKEND_URL` trỏ tới Render, `APP_ORIGIN` là origin frontend qua HTTPS, và `PROXY_SHARED_SECRET` khớp backend. |
| Render | Dùng `backend/` làm Docker build context với `backend/Dockerfile`. Cấu hình `SPRING_PROFILES_ACTIVE=prod`, `APP_ENV=prod`, `APP_ORIGIN`, `RATE_LIMIT_SECRET`, `PROXY_SHARED_SECRET`, `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` và `SPRING_DATASOURCE_PASSWORD`. Đặt health check là `/actuator/health`. |
| Neon | Dùng PostgreSQL với `sslmode=require`. Chuẩn bị kết nối trực tiếp cho migration, sao lưu và phục hồi. Profile web `prod` dùng Hikari tối đa 5 kết nối và tắt Flyway khi khởi động. |
| Cloudinary | Trên Render, đặt `STORAGE_DRIVER=cloudinary`, `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET` và `CLOUDINARY_FOLDER`. Dùng thư mục riêng theo môi trường, ví dụ `library/staging` và `library/prod`. |

Dùng giá trị riêng theo môi trường. `RATE_LIMIT_SECRET` và `PROXY_SHARED_SECRET` cần là chuỗi ngẫu nhiên ít nhất 32 ký tự. Lưu giá trị bí mật trong cấu hình của dịch vụ hoặc phiên terminal vận hành.

## Triển khai

1. **Xác định phạm vi.** Ghi commit định phát hành, kết quả CI của commit đó, các thay đổi schema và bản triển khai gần nhất đã chạy ổn. Bản sửa chỉ ở frontend như CSS thông báo đi theo luồng Vercel từ `main`. Với thay đổi schema, lên lịch sao lưu và migration trước khi backend mới nhận lưu lượng.
2. **Sao lưu DB trước migration.** Nạp URL kết nối trực tiếp dạng URI PostgreSQL vào `PG_BACKUP_URL`. Chạy từ thư mục gốc repo trên máy có `pg_dump` và lưu lại tên bản sao lưu.

   ```powershell
   if (-not $env:PG_BACKUP_URL) { throw "Cần đặt PG_BACKUP_URL cho DB đích" }
   $backupPath = "backups\pre-release-$(Get-Date -Format yyyyMMdd-HHmmss).dump"
   .\scripts\backup-db.ps1 -ConnectionUrl $env:PG_BACKUP_URL -OutputPath $backupPath
   ```

3. **Chạy Flyway nếu release có migration.** Dùng JAR của commit cần phát hành và cấu hình backend tương ứng từ bảng trên. Nạp `SPRING_FLYWAY_URL` với URL JDBC kết nối trực tiếp đến cùng DB, ví dụ `jdbc:postgresql://<direct-host>/<database>?sslmode=require`. Cấp `SPRING_FLYWAY_USER` và `SPRING_FLYWAY_PASSWORD` cho tài khoản chạy migration. Chạy từ `backend/` trong checkout đầy đủ để CLI đọc được `../content`. Lệnh khởi động Flyway trước khi CLI kiểm tra dữ liệu mẫu. [Cấu hình Flyway trong Spring Boot](https://docs.spring.io/spring-boot/how-to/data-initialization.html).

   ```powershell
   if (-not $env:SPRING_FLYWAY_URL) { throw "Cần đặt SPRING_FLYWAY_URL cho DB đích" }
   java -jar target\library-backend-0.0.1-SNAPSHOT.jar --spring.profiles.active=prod,cli --spring.flyway.enabled=true --app.command=validate-content
   if ($LASTEXITCODE -ne 0) { throw "Migration hoặc kiểm tra dữ liệu thất bại. Xem log và flyway_schema_history." }
   ```

   Đối chiếu phiên bản và trạng thái thành công trong `flyway_schema_history` với các file SQL của release. Nếu CLI lỗi sau khi Flyway đã chạy, kiểm tra schema thực tế trước khi thử lại. Với một DB mới, dùng `create-admin` để tạo tài khoản đầu tiên rồi xóa `ADMIN_EMAIL` và `ADMIN_PASSWORD` khỏi phiên terminal. Chạy `seed-demo` riêng khi môi trường được dùng để trình diễn dữ liệu demo.
4. **Phát hành ứng dụng.** Deploy backend từ commit đã chọn trên Render nếu release thay đổi backend. Đợi health check đạt rồi phát hành frontend phụ thuộc API mới. Kiểm tra commit của deployment Production trên Vercel sau khi Git đẩy lên `main`.
5. **Kiểm tra sau deploy.** Ghi commit, URL, kết quả và tình trạng các bước còn chờ vào [báo cáo QA](./08-qa-uat-verification-report.md).

## Kiểm tra sau deploy

- Mở **`/actuator/health`** trên URL backend Render. Kỳ vọng HTTP `200` với `status=UP`.
- Mở **`/api/v1/system/ping`** trên URL frontend. Kỳ vọng HTTP `200` với `data.service=library-backend` và `data.status=ok`.
- Kiểm tra **luồng đọc** từ trang chủ đến chương công khai, rồi thử một slug không tồn tại để kiểm tra HTTP `404`.
- Dùng **tài khoản thử nghiệm** kiểm tra tủ sách, Đọc tiếp và chuông thông báo ở chiều rộng khoảng `360px`. Với thay đổi xác thực, kiểm tra cookie `__Host-library_session` có `Secure` trên HTTPS.
- Nếu **Vercel Deployment Protection** yêu cầu xác thực, đăng nhập bằng tài khoản được cấp quyền rồi mở lại URL đích. Ghi cả trạng thái deployment và kết quả kiểm tra trực tiếp.

## Khôi phục bản ổn định

1. Khôi phục **frontend** trong Vercel bằng cách chọn deployment Production đã chạy ổn và dùng **Instant Rollback**. Kiểm tra domain chính trỏ về deployment đích. [Hướng dẫn Vercel](https://vercel.com/docs/instant-rollback).
2. Khôi phục **backend** trong Render qua **Deploys → Rollback**. Chọn bản thành công đã xác minh tương thích với schema đang chạy. Kiểm tra lại biến môi trường và health check. Render tắt autodeploy khi rollback qua dashboard. Bật lại sau khi vấn đề đã được xử lý. [Hướng dẫn Render](https://render.com/docs/rollbacks).
3. Nếu cần khôi phục **schema hoặc dữ liệu**, tạo DB Neon đích trống. Xác định dữ liệu phát sinh sau mốc sao lưu cần được giữ lại trước khi chuyển kết nối. Nạp URL trực tiếp của DB đích vào `PG_RESTORE_URL` và chạy từ gốc repo trên máy có `psql` và `pg_restore`.

   ```powershell
   if (-not $env:PG_RESTORE_URL) { throw "Cần đặt PG_RESTORE_URL cho DB khôi phục" }
   $backupPath = Read-Host "Nhập đường dẫn đến tệp dump đã xác minh"
   .\scripts\restore-db.ps1 -BackupPath $backupPath -ConnectionUrl $env:PG_RESTORE_URL
   ```

   Script phục hồi trong một giao dịch, thu hồi phiên và in số dòng để đối chiếu. So sánh với mốc backup, xác nhận phiên bản Flyway và kiểm tra nghiệp vụ trên DB khôi phục trước khi chuyển `SPRING_DATASOURCE_*` của Render sang DB đó. Phát hành lại backend tương thích với schema đích rồi kiểm tra lại frontend, backend và luồng đăng nhập.
