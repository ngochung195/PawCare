# PawCare

> **Hành trình chăm sóc chung cho mọi thú cưng.**

## 1. Tổng quan dự án

**PawCare** là nền tảng web quản lý chăm sóc thú cưng theo **Hộ gia đình (Household)** được xây dựng bằng **Java 17, Spring Boot 3.4, Thymeleaf và MySQL 8**. Ứng dụng giúp các thành viên trong cùng một hộ gia đình phối hợp quản lý hồ sơ thú cưng, hồ sơ sức khỏe, lịch tiêm phòng, lịch chăm sóc định kỳ, nhật ký chăm sóc bất biến, nhắc nhở tự động và chi phí hàng tháng với cơ chế tách biệt dữ liệu nghiêm ngặt theo từng Household — đồng thời tích hợp **Admin Console** riêng biệt cho quản trị hệ thống, kiểm toán (Audit Log) và giám sát vận hành.

---

## 2. Tính năng chính

### Nền tảng Người dùng (User Platform)
- **Xác thực & Tài khoản:** Đăng ký / đăng nhập / đăng xuất theo Session, mã hóa mật khẩu bằng BCrypt, quản lý hồ sơ cá nhân và đổi mật khẩu.
- **Quản lý Hộ gia đình (Household):** Tạo hộ gia đình, chuyển đổi Household đang hoạt động, mời thành viên qua email, chấp nhận / từ chối / thu hồi lời mời và phân quyền `OWNER` / `MEMBER`.
- **Hồ sơ Thú cưng:** CRUD đầy đủ cho thú cưng (Chó, Mèo, Chim, Thỏ, Chuột Hamster, Cá, Khác), tải ảnh đại diện có kiểm tra định dạng & dung lượng, lưu trữ mềm, tìm kiếm và lọc theo loài.
- **Hồ sơ Sức khỏe & Tiêm phòng:** Ghi nhận lịch sử khám bệnh, dị ứng, thuốc men, phẫu thuật và theo dõi mũi tiêm kèm trạng thái mũi nhắc tiếp theo.
- **Lịch chăm sóc & Nhật ký bất biến:** Tạo công việc định kỳ (hàng ngày, hàng tuần, hàng tháng, một lần), phân công thành viên, đánh dấu hoàn thành và lưu lịch sử chăm sóc bất biến (append-only).
- **Nhắc nhở tự động & Thông báo:** Background worker (`ReminderDispatchWorker`) chạy theo lịch có cơ chế chống trùng lặp (idempotent) tạo thông báo trong ứng dụng.
- **Quản lý Chi phí:** Ghi nhận chi phí thú cưng dùng kiểu `BigDecimal`, lọc theo thú cưng / danh mục / khoảng ngày và tổng hợp chi tiêu theo tháng.
- **User Dashboard:** Tổng quan tập trung cho từng hộ gia đình gồm thú cưng, công việc sắp tới, nhắc nhở quá hạn, hoạt động gần đây và tổng chi phí tháng.

### Cổng Quản trị (Admin Console `/admin/**`, chỉ dành cho `ROLE_ADMIN`)
- **Admin Dashboard (`/admin`):** 8 chỉ số thống kê trực tiếp từ database, biểu đồ tăng trưởng Người dùng & Hộ gia đình theo tháng, biểu đồ phân bố loài thú cưng và danh sách hoạt động gần đây (không lộ dữ liệu riêng tư).
- **Quản lý Người dùng (`/admin/users`):** Tìm kiếm, lọc vai trò/trạng thái, sắp xếp, phân trang trực tiếp từ DB, xem chi tiết, khóa/mở khóa tài khoản có **hủy phiên đăng nhập ngay lập tức**, quản lý vai trò và chặn khóa/hạ quyền tài khoản `ADMIN` cuối cùng.
- **Quản lý Hộ gia đình (`/admin/households`):** Giám sát chỉ đọc toàn hệ thống, thống kê thành viên & thú cưng tối ưu (không N+1), không hiển thị nội dung hồ sơ sức khỏe riêng tư.
- **Quản lý Thú cưng (`/admin/pets`):** Giám sát chỉ đọc toàn bộ thú cưng theo loài và hộ gia đình, loại trừ tuyệt đối ghi chú riêng của người chăm sóc (`notes`) và Health Records.
- **Nhật ký hoạt động (`/admin/audit-logs`):** Nhật ký kiểm toán bất biến (không cho sửa/xóa) ghi nhận các hành động quản trị quan trọng (`USER_LOCK`, `USER_UNLOCK`, `USER_ROLE_CHANGE`) kèm cơ chế tự động che (`[REDACTED]`) dữ liệu nhạy cảm.
- **Giám sát hệ thống (`/admin/monitoring`):** Hiển thị trạng thái ứng dụng, thời gian hoạt động (uptime), tình trạng kết nối CSDL & độ trễ, bộ nhớ JVM Heap/CPU và endpoint JSON được bảo vệ `/admin/monitoring/health`.

---

## 3. Công nghệ sử dụng

| Tầng | Công nghệ |
| :--- | :--- |
| **Backend** | Java 17, Spring Boot 3.4.3, Spring MVC, Spring Data JPA / Hibernate 6.6, Spring Security 6 (Session + `@EnableMethodSecurity`), Jakarta Validation, Spring Scheduling |
| **Frontend** | Thymeleaf, HTML5, CSS3 (CSS Variables), Vanilla JavaScript, Bootstrap 5.3, Chart.js 4.4, SVG Icons |
| **Cơ sở dữ liệu & Migration** | MySQL 8.x, Flyway (`V1`–`V9`), HikariCP |
| **Build, Test & Container** | Maven 3.9+, JUnit 5, Mockito, Spring Security Test, H2 (môi trường test), Docker (multi-stage Eclipse Temurin 17) |

---

## 4. Kiến trúc hệ thống

PawCare áp dụng kiến trúc **Modular Monolith + Layered Architecture** (`Controller -> Service -> Repository -> Entity`):

```text
src/main/java/com/pawcare/
├── admin/          # Admin Dashboard, Người dùng, Hộ gia đình, Thú cưng, Audit Log, Giám sát
├── care/           # Lịch chăm sóc (Care Tasks) & Nhật ký chăm sóc (Care Logs)
├── common/         # BaseAuditEntity, GlobalExceptionHandler, FileStorageService
├── config/         # SecurityConfig, WebMvcConfig
├── dashboard/      # Tổng hợp dữ liệu User Dashboard
├── expense/        # Quản lý chi phí & thống kê theo tháng
├── health/         # Hồ sơ sức khỏe & Tiêm phòng
├── household/      # Hộ gia đình, Thành viên, Lời mời, HouseholdContext
├── notification/   # Nhắc nhở tự động, Dispatch Worker & Thông báo
├── pet/            # Hồ sơ thú cưng & Phân quyền theo Household
├── security/       # CustomUserDetails, Auth Handlers, AccountStatusEnforcementFilter
└── user/           # Tài khoản người dùng, Đăng ký, Hồ sơ, Đổi mật khẩu
```

- **Tách biệt chặt chẽ:** Mọi truy vấn phía Người dùng đều bắt buộc ràng buộc theo `householdId` đã xác thực quyền thành viên. Mọi màn hình Admin sử dụng `admin-layout.html` độc lập và bảo vệ bằng `@PreAuthorize("hasRole('ADMIN')")` ở cả Controller và Service.

---

## 5. Thiết kế cơ sở dữ liệu

Quản lý toàn bộ schema bằng **Flyway Migrations** (`src/main/resources/db/migration/`):

- `V1` — `users` (email duy nhất, `password_hash` BCrypt, `role`, `status`)
- `V2` — `households`, `household_members`, `household_invitations`
- `V3` — `pets`
- `V4` — Chuẩn hóa trạng thái Household (`ARCHIVED` → `LOCKED`)
- `V5` — `health_records`, `vaccinations`
- `V6` — `care_tasks`, `care_logs`
- `V7` — `reminders`, `notifications` (có ràng buộc chống trùng lặp)
- `V8` — `expenses` (`DECIMAL(14,2)`)
- `V9` — `admin_audit_logs` (bảng nhật ký kiểm toán bất biến kèm index tìm kiếm)

---

## 6. Yêu cầu & Cài đặt

### Yêu cầu môi trường
- **JDK 17+**
- **Apache Maven 3.9+**
- **MySQL 8.x**
- **Git**

### Các bước cài đặt
1. Clone mã nguồn:
   ```bash
   git clone <your-repository-url>
   cd PawCare
   ```
2. Tạo database MySQL local:
   ```sql
   CREATE DATABASE pawcare_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   ```

---

## 7. Cấu hình Local

Sao chép file mẫu `.env.example` thành `.env` (file `.env` đã được loại trừ trong `.gitignore`) và điền thông tin MySQL local của bạn:

```bash
cp .env.example .env
```

Spring Boot tự động nạp `.env` khi khởi chạy (`spring.config.import: optional:file:.env[.properties]`). Tuyệt đối không commit `.env`, `local.env` hoặc `application-local.*` lên Git.

---

## 8. Biến môi trường (Environment Variables)

Toàn bộ thông tin kết nối và cấu hình nhạy cảm được nạp qua biến môi trường:

| Biến môi trường | Bắt buộc | Mặc định | Mô tả |
| :--- | :---: | :--- | :--- |
| `DB_URL` | Có | — | Chuỗi kết nối JDBC MySQL (ví dụ: `jdbc:mysql://localhost:3306/pawcare_db?useSSL=false&serverTimezone=Asia/Ho_Chi_Minh&allowPublicKeyRetrieval=true`) |
| `DB_USERNAME` | Có | — | Tên đăng nhập CSDL (chỉ dùng placeholder trong `.env.example`) |
| `DB_PASSWORD` | Có | — | Mật khẩu CSDL (chỉ dùng placeholder trong `.env.example`) |
| `SPRING_PROFILES_ACTIVE` | Không | `local` | Profile Spring đang chạy (`local`, `prod`, `test`) |
| `JPA_DDL_AUTO` | Không | `validate` | Chế độ kiểm tra schema của Hibernate (luôn để `validate` ở production) |
| `PORT` / `SERVER_PORT` | Không | `8080` | Cổng chạy ứng dụng (`PORT` được ưu tiên trên Render) |
| `SESSION_COOKIE_SECURE` | Không | `false` (`true` ở `prod`) | Bật `true` khi chạy qua HTTPS/TLS trên production |
| `UPLOAD_DIR` | Không | `uploads` | Thư mục lưu ảnh đại diện thú cưng tải lên |

---

## 9. Chạy dự án

- **Chạy ứng dụng ở máy local:**
  ```bash
  mvn spring-boot:run
  ```
- Truy cập trình duyệt tại `http://localhost:8080/`.
- Flyway sẽ tự động chạy các migration `V1`–`V9` trên MySQL ngay khi ứng dụng khởi động.

---

## 10. Kiểm thử (Testing)

Toàn bộ test tự động chạy trên database **H2 in-memory** cô lập (`application-test.yml`), không ảnh hưởng dữ liệu MySQL local:

```bash
# Chạy toàn bộ Unit, Repository, Service, Security và Integration Test
mvn test

# Build sạch, chạy toàn bộ test và đóng gói file JAR
mvn clean verify
```

---

## 11. Triển khai lên Render (Deployment)

Dự án đã tích hợp sẵn `Dockerfile` đa tầng (Maven + Eclipse Temurin 17 JRE, chạy dưới user không phải root `pawcare`, tối ưu RAM container, múi giờ `Asia/Ho_Chi_Minh`) và `application-prod.yml` (`forward-headers-strategy: native`, `SESSION_COOKIE_SECURE=true`, ẩn stack trace).

### Lưu ý quan trọng về nền tảng Render
- **Java Runtime:** Render triển khai Spring Boot thông qua **Docker** (`Dockerfile` ở thư mục gốc).
- **Port Binding:** Render tự cấp biến môi trường `PORT`. PawCare đã cấu hình `server.port: ${PORT:${SERVER_PORT:8080}}`.
- **Cơ sở dữ liệu MySQL:** Render không cung cấp dịch vụ MySQL miễn phí tích hợp sẵn. Bạn có thể chọn:
  1. Dùng dịch vụ MySQL 8 bên ngoài có hỗ trợ TLS/SSL (Aiven, TiDB Cloud, Railway, AWS RDS...) và điền vào `DB_URL`, hoặc
  2. Triển khai MySQL dạng **Private Service** trả phí trên Render kèm **Persistent Disk** gắn tại `/var/lib/mysql`.
- **Lưu trữ file upload (`uploads/`):** Ổ đĩa của Web Service trên Render sẽ bị xóa trắng sau mỗi lần restart/redeploy nếu không gắn **Persistent Disk** (mount vào `/app/uploads`) hoặc chuyển sang dịch vụ lưu trữ đối tượng (S3 / Cloudflare R2 / Cloudinary).
- **Gói Free:** Web Service miễn phí trên Render sẽ tự tạm ngủ sau ~15 phút không có truy cập (~50 giây để khởi động lại khi có request mới).

### Hướng dẫn triển khai từng bước trên Render
1. Đẩy mã nguồn (đã kiểm tra sạch secret) lên GitHub.
2. Mở **Render Dashboard** → **New +** → **Web Service** và kết nối repository `PawCare`.
3. Chọn **Language: Docker** (Render tự nhận diện `Dockerfile`).
4. Mở mục **Environment** và thêm các biến môi trường (nhập trực tiếp trên Render, không commit vào Git):
   - `DB_URL` = `jdbc:mysql://<host>:<port>/<db_name>?useSSL=true&serverTimezone=Asia/Ho_Chi_Minh`
   - `DB_USERNAME` = `<ten_dang_nhap_db_production>`
   - `DB_PASSWORD` = `<mat_khau_db_production>`
   - `SPRING_PROFILES_ACTIVE` = `prod`
   - `JPA_DDL_AUTO` = `validate`
   - `SESSION_COOKIE_SECURE` = `true`
   - `UPLOAD_DIR` = `/app/uploads`
5. Lưu cấu hình và bấm **Deploy / Redeploy**.
6. Kiểm tra log khởi động trên Render để xác nhận Flyway `V1`–`V9` chạy thành công và không có secret nào bị in ra log.
7. Kiểm tra hoạt động qua `GET /login` (công khai) và `GET /admin/monitoring/health` (đăng nhập `ROLE_ADMIN`).

### Quy trình xử lý nếu lỡ đẩy secret lên Git
1. **Đổi hoặc thu hồi ngay** mật khẩu / thông tin bị lộ tại nhà cung cấp database.
2. Đánh giá phạm vi ảnh hưởng và kiểm tra nhật ký truy cập.
3. Xóa secret khỏi lịch sử Git (`git filter-repo` hoặc BFG Repo-Cleaner) nếu cần; chỉ force-push sau khi thống nhất rõ rủi ro.
4. Cập nhật secret mới trong **Render Environment Variables** và tiến hành Redeploy.

---

## 12. Ảnh chụp màn hình (Screenshots)

- Trang chủ & Đăng nhập / Đăng ký (`/`, `/login`, `/register`)
- User Dashboard & Bộ chuyển đổi Hộ gia đình (`/dashboard`)
- Thú cưng, Hồ sơ sức khỏe, Lịch chăm sóc & Chi phí (`/pets`, `/health`, `/care-tasks`, `/expenses`)
- Admin Console: Dashboard, Người dùng, Hộ gia đình, Thú cưng, Nhật ký hoạt động & Giám sát hệ thống (`/admin/**`)

---

## 13. Hướng phát triển tiếp theo

- Tích hợp lưu trữ đám mây (AWS S3 / Cloudflare R2 / Cloudinary) cho ảnh đại diện thú cưng.
- Bổ sung kênh gửi thông báo qua Email / Web Push bên cạnh thông báo trong ứng dụng.
- Thêm giới hạn tần suất đăng nhập (rate limiting) chống tấn công dò mật khẩu.
- Xuất báo cáo chi phí và lịch sử sức khỏe định dạng CSV/PDF.
