# PawCare

> **Hành trình chăm sóc chung cho mọi thú cưng.**

## 1. Tổng quan dự án

**PawCare** là nền tảng web quản lý chăm sóc thú cưng **đa tổ chức (Multi-Organization)** kết hợp hai mô hình vận hành trên cùng một hệ thống:
1. **Hộ gia đình (`HOUSEHOLD`):** Các thành viên gia đình phối hợp quản lý hồ sơ thú cưng, sức khỏe, tiêm phòng, lịch chăm sóc đa hạng mục thông minh (Smart Time Slot Picker), checklist từng bước, ảnh minh chứng Before/After, nhật ký chăm sóc bất biến (Care Journal), nhắc nhở tự động và chi phí hàng tháng.
2. **Cửa hàng chăm sóc thú cưng (`PET_SHOP`):** Quản lý khách hàng (có/không có tài khoản), quyền sở hữu thú cưng & liên kết xuyên tổ chức có kiểm soát quyền riêng tư, hồ sơ nhân viên, ca làm việc, danh mục dịch vụ & quy trình mẫu, lịch hẹn đa dịch vụ, phân công nhân viên, thực hiện từng bước kèm ảnh riêng tư và nhật ký hoạt động tổ chức (Audit Log).
3. **Cổng Quản trị nền tảng (`ADMIN CONSOLE` – `/admin/**`):** Quản lý người dùng, tổ chức (Household & Pet Shop), phân quyền động (Dynamic RBAC), danh mục dịch vụ hệ thống, thú cưng toàn hệ thống, nhật ký kiểm toán đa tổ chức và giám sát vận hành.

---

## 2. Công nghệ & Kiến trúc hệ thống

### Stack công nghệ
| Tầng | Công nghệ |
| :--- | :--- |
| **Backend** | Java 17, Spring Boot 3.4.3, Spring MVC, Spring Data JPA / Hibernate 6.6, Spring Security 6 (Session + Dynamic RBAC `@PreAuthorize`), Jakarta Validation, Spring Scheduling |
| **Frontend** | Thymeleaf, HTML5, CSS3 (CSS Variables), Vanilla JavaScript, Bootstrap 5.3, Chart.js 4.4 |
| **Database & Migration** | MySQL 8.0 (`utf8mb4`), Flyway (`V1`–`V30`, **39 bảng nghiệp vụ**), HikariCP |
| **Build, Test & Container** | Maven 3.9+, JUnit 5, Spring Security Test, H2 (`test` profile), Docker (multi-stage Eclipse Temurin 17) |

### Kiến trúc Modular Monolith
```text
src/main/java/com/pawcare/
├── admin/          # Admin Dashboard, Users, Organizations, Roles, System Catalog, Pets, Audit Log, Monitoring
├── appointment/    # Lịch hẹn đa dịch vụ, Appointment Tasks, Staff Assignment, Care Execution & Care Photos
├── care/           # Lịch chăm sóc Household đa hạng mục, Smart Time Slot, Checklist, Photos & Care Journal
├── catalog/        # Care Task Catalog (System & Org-custom) & Care Task Step Templates
├── common/         # BaseAuditEntity, GlobalExceptionHandler, StorageService (Public & Private)
├── config/         # SecurityConfig, WebMvcConfig
├── customer/       # Khách hàng Pet Shop & yêu cầu ngừng hoạt động
├── dashboard/      # User Dashboard & Workspace Switcher
├── employee/       # Hồ sơ nhân viên Pet Shop
├── expense/        # Quản lý chi phí thú cưng
├── health/         # Hồ sơ sức khỏe & Tiêm phòng
├── household/      # Hộ gia đình, Thành viên & Lời mời
├── notification/   # Nhắc nhở tự động, ReminderDispatchWorker & Thông báo
├── organization/   # Multi-Organization, Invite Codes, Join Requests, Ownership Transfer & Dynamic RBAC
├── pet/            # Hồ sơ thú cưng, Pet Ownerships & Organization-Pet Privacy Links
├── security/       # CustomUserDetails, ActiveOrganizationResolver, PermissionGuard, AccountStatusEnforcementFilter
├── shift/          # Ca làm việc (Work Shifts) & Phân công ca (Shift Assignments)
└── user/           # Tài khoản người dùng, Đăng ký, Hồ sơ, Đổi mật khẩu
```

- **Tách biệt Multi-Tenancy:** Mọi truy vấn dữ liệu đều gắn chặt với `organizationId` / `householdId` đang hoạt động và được kiểm tra quyền qua **Dynamic RBAC** (`roles` + `permissions` + `role_permissions` + `organization_member_roles`). Nhân viên Pet Shop chỉ xem được lịch hẹn được phân công (`APPOINTMENT_VIEW_OWN`) trừ khi có `APPOINTMENT_VIEW_ALL`.

---

## 3. Sơ đồ quan hệ dữ liệu tổng quát (ERD)

```mermaid
erDiagram
    USERS ||--o{ ORGANIZATION_MEMBERS : joins
    ORGANIZATIONS ||--o{ ORGANIZATION_MEMBERS : has
    ORGANIZATIONS ||--o| HOUSEHOLDS : links
    ORGANIZATION_MEMBERS ||--o{ ORGANIZATION_MEMBER_ROLES : assigned
    ROLES ||--o{ ORGANIZATION_MEMBER_ROLES : grants
    ROLES ||--o{ ROLE_PERMISSIONS : maps
    PERMISSIONS ||--o{ ROLE_PERMISSIONS : defines

    ORGANIZATIONS ||--o{ CUSTOMERS : serves
    ORGANIZATIONS ||--o{ EMPLOYEE_PROFILES : employs
    ORGANIZATIONS ||--o{ WORK_SHIFTS : defines
    WORK_SHIFTS ||--o{ SHIFT_ASSIGNMENTS : schedules
    EMPLOYEE_PROFILES ||--o{ SHIFT_ASSIGNMENTS : works

    PETS ||--o{ PET_OWNERSHIPS : owned_by
    PETS ||--o{ ORGANIZATION_PET_LINKS : linked_to
    ORGANIZATIONS ||--o{ ORGANIZATION_PET_LINKS : accesses

    ORGANIZATIONS ||--o{ CARE_TASK_CATALOG : customizes
    CARE_TASK_CATALOG ||--o{ CARE_TASK_STEP_TEMPLATES : defines

    ORGANIZATIONS ||--o{ APPOINTMENTS : books
    CUSTOMERS ||--o{ APPOINTMENTS : places
    PETS ||--o{ APPOINTMENTS : receives
    APPOINTMENTS ||--o{ APPOINTMENT_TASKS : includes
    APPOINTMENTS ||--o{ APPOINTMENT_STAFF : assigned
    APPOINTMENT_TASKS ||--o{ CARE_STEP_INSTANCES : tracks
    APPOINTMENTS ||--o{ CARE_PHOTOS : attaches

    HOUSEHOLDS ||--o{ CARE_TASKS : schedules
    CARE_TASKS ||--o{ CARE_TASK_ITEMS : contains
    CARE_TASKS ||--o{ CARE_TASK_STEPS : checklist
    CARE_TASKS ||--o{ CARE_TASK_PHOTOS : evidences
    CARE_TASKS ||--o{ CARE_LOGS : logs

    PETS ||--o{ HEALTH_RECORDS : has
    PETS ||--o{ VACCINATIONS : receives
    HOUSEHOLDS ||--o{ EXPENSES : tracks
    HOUSEHOLDS ||--o{ REMINDERS : triggers
    USERS ||--o{ NOTIFICATIONS : receives
    ORGANIZATIONS ||--o{ ADMIN_AUDIT_LOGS : audits
```

---

## 4. Database Migration Guide (Flyway `V1`–`V30`)

Toàn bộ **39 bảng nghiệp vụ** và **System Data** được Flyway quản lý tự động trong `src/main/resources/db/migration/`:

- **`V1`–`V9` (Core Household & Admin):** `users`, `households`, `household_members`, `household_invitations`, `pets`, `health_records`, `vaccinations`, `care_tasks`, `care_logs`, `reminders`, `notifications`, `expenses`, `admin_audit_logs`.
- **`V10`–`V15` (Multi-Organization & Dynamic RBAC):** `organizations`, `organization_members`, `roles` (6 vai trò bảo vệ), `permissions` (24 quyền), `role_permissions` (81 ánh xạ), `organization_member_roles`, `org_invite_codes`, `org_join_requests`, `org_ownership_transfers`.
- **`V16`–`V21` (Pet Shop CRM, Ownership, Privacy & HR):** `customers`, `pet_ownerships`, `organization_pet_links`, `employee_profiles`, `work_shifts`, `shift_assignments`, `customer_deactivation_requests`.
- **`V22`–`V27` (Catalog, Appointments & Execution):** `care_task_catalog` (7 System `SYS-*`), `care_task_step_templates`, `appointments`, `appointment_tasks`, `appointment_staff`, `care_step_instances`, `care_photos`.
- **`V28`–`V29` (Household Multi-Item Care Schedule & Care Journal):** Mở rộng `care_task_catalog` (`audience_scope` + 4 System `HH-*`), `care_task_items`, `care_task_steps`, `care_task_photos`.
- **`V30` (Multi-Organization Audit Log):** Mở rộng `admin_audit_logs` thêm `organization_id`, `before_snapshot`, `after_snapshot` và composite indexes.

> **Nguyên tắc bắt buộc:** Không sửa các file migration đã áp dụng (`V1`–`V30`). Khi khởi động trên DB cũ (ví dụ DB Render từ phiên bản trước), Flyway tự động áp dụng tuần tự các migration mới và backfill an toàn mà không làm mất dữ liệu hiện có.

---

## 5. Cấu hình biến môi trường (Environment Configuration)

Không commit `.env`, `local.env`, `local-db/`, `scripts/seed/*.sql` hay `uploads-private/` lên GitHub. Sao chép `.env.example` thành `.env` cho máy Local; trên Render nhập trực tiếp trong **Render Environment Variables**:

| Biến môi trường | Bắt buộc | Mặc định | Mô tả |
| :--- | :---: | :--- | :--- |
| `DB_URL` | Có | — | JDBC URL MySQL 8 (Production bật `useSSL=true&serverTimezone=Asia/Ho_Chi_Minh`) |
| `DB_USERNAME` | Có | — | Tài khoản kết nối MySQL |
| `DB_PASSWORD` | Có | — | Mật khẩu kết nối MySQL |
| `SPRING_PROFILES_ACTIVE` | Có | `local` (`prod` trong Docker) | Profile hoạt động (`local`, `prod`, `test`) |
| `JPA_DDL_AUTO` | Không | `validate` | Luôn giữ `validate` ở Production |
| `PORT` / `SERVER_PORT` | Không | `8080` | Cổng chạy ứng dụng (`PORT` do Render tự cấp) |
| `SESSION_COOKIE_SECURE` | Không | `false` (`true` ở `prod`) | Bật `true` khi chạy HTTPS trên Render |
| `STORAGE_PROVIDER` | Không | `LOCAL` | Cơ chế lưu trữ ảnh |
| `UPLOAD_DIR` | Không | `uploads` (`/app/uploads` trong Docker) | Thư mục lưu ảnh đại diện công khai |
| `PRIVATE_UPLOAD_DIR` | Không | `uploads-private` (`/app/uploads-private` trong Docker) | Thư mục lưu ảnh chăm sóc riêng tư (Before/After) |
| `MAX_PHOTO_SIZE_BYTES` | Không | `5242880` | Giới hạn dung lượng tối đa 1 ảnh (5MB) |
| `SPRING_SERVLET_MULTIPART_MAX_FILE_SIZE` | Không | `5MB` | Giới hạn multipart 1 file |
| `SPRING_SERVLET_MULTIPART_MAX_REQUEST_SIZE` | Không | `6MB` | Giới hạn multipart 1 request |

---

## 6. Hướng dẫn phát triển Local (Local Development Guide)

1. Yêu cầu: **JDK 17+**, **Maven 3.9+**, **MySQL 8.x**.
2. Tạo DB: `CREATE DATABASE pawcare_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;`
3. Tạo `.env` từ `.env.example` và điền thông tin MySQL Local.
4. Khởi chạy ứng dụng (Flyway tự chạy `V1`–`V30`):
   ```powershell
   mvn spring-boot:run
   ```
5. (Tùy chọn) Nạp dữ liệu Demo tích lũy trên Local (idempotent, chạy nhiều lần an toàn):
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\scripts\run-demo-enrichment.ps1
   ```
6. Chạy toàn bộ bộ kiểm thử tự động (219 tests trên H2 in-memory):
   ```powershell
   mvn clean verify
   ```

---

## 7. Hướng dẫn triển khai & nâng cấp trên Render (Render Deployment Guide)

Dự án đóng gói bằng `Dockerfile` đa tầng (Maven + Eclipse Temurin 17 JRE, user non-root `pawcare`, sẵn `/app/uploads` & `/app/uploads-private`, múi giờ `Asia/Ho_Chi_Minh`) và `application-prod.yml`.

### Quy trình nâng cấp / triển khai chuẩn (16 bước)
1. **Backup Database Production** tại nhà cung cấp MySQL trước khi triển khai.
2. **Kiểm tra GitHub & `.gitignore`:** Bảo đảm không có `.env`, `local-db/`, `scripts/seed/*.sql` hay secret.
3. **Push mã nguồn hoàn chỉnh** lên nhánh triển khai GitHub.
4. **Kiểm tra Production Database** đang kết nối sẵn với Render.
5. **Kiểm tra / bổ sung Environment Variables trên Render** (giữ nguyên biến cũ, bổ sung `PRIVATE_UPLOAD_DIR` nếu dùng Persistent Disk).
6. **Cấu hình Storage:** Nếu dùng **Render Persistent Disk** (khuyến nghị cho Production lâu dài), mount vào `/var/data/pawcare` và đặt `UPLOAD_DIR=/var/data/pawcare/uploads`, `PRIVATE_UPLOAD_DIR=/var/data/pawcare/uploads-private`. *(Trên gói Free không có Persistent Disk, ảnh lưu tại `/app/uploads` và `/app/uploads-private` sẽ bị xóa khi container restart/redeploy.)*
7. **Deploy / Manual Deploy** trên Render Dashboard (Docker build tự chạy `mvn clean package -DskipTests -B`).
8. **Theo dõi Render Logs:** Xác nhận Flyway áp dụng sạch đến `V30` và ứng dụng khởi động trên `$PORT`.
9. **Kiểm tra Health Check:** `GET /login` (200 OK) và `GET /admin/monitoring/health` (đăng nhập `ROLE_ADMIN`).
10. **Kiểm tra Đăng nhập / Đăng xuất** và Session cookie bảo mật.
11. **Kiểm tra Household:** Dashboard, Thú cưng, Lịch chăm sóc đa hạng mục, Checklist & Care Journal.
12. **Kiểm tra Pet Shop:** Chuyển Workspace, Khách hàng, Nhân viên, Ca làm việc, Lịch hẹn, Thực hiện bước & Audit Log.
13. **Kiểm tra Admin Console:** `/admin`, Người dùng, Tổ chức, Vai trò & phân quyền, Danh mục hệ thống, Nhật ký hoạt động.
14. **Kiểm tra tải & xem ảnh** (avatar & ảnh Before/After riêng tư).
15. **Kiểm tra dữ liệu & tách biệt Multi-Tenancy.**
16. **Xác nhận hệ thống ổn định** và lưu mốc phiên bản.

### Rollback / Restore khi có sự cố
- **Rollback mã nguồn:** Dùng tính năng **Rollback** trên Render Dashboard về bản deploy ổn định trước đó.
- **Restore Database:** Khôi phục từ bản snapshot/backup của nhà cung cấp MySQL chụp ở Bước 1.

---

## 8. Backup & Restore Guide (Local)

Xem chi tiết tại [scripts/README.md](scripts/README.md) và [scripts/seed/README.md](scripts/seed/README.md):
- **Sao lưu Local DB (đủ 39 bảng, tự động lưu snapshot timestamp bản cũ tại `local-db/backups/`):**
  ```powershell
  powershell -ExecutionPolicy Bypass -File .\scripts\export-local-db.ps1
  ```
- **Kiểm tra trước khi phục hồi/import (`-DryRun`, chống ghi đè xung đột):**
  ```powershell
  powershell -ExecutionPolicy Bypass -File .\scripts\import-data.ps1 -DryRun
  ```
- **Import chính thức (chỉ chạy sau khi `-DryRun` báo 0 xung đột):**
  ```powershell
  powershell -ExecutionPolicy Bypass -File .\scripts\import-data.ps1
  ```

---

## 9. Hướng dẫn sử dụng nhanh (User Guide)

- **Người dùng Hộ gia đình (`HOUSEHOLD`):** Đăng nhập tại `/login` → chọn Household trên thanh chuyển đổi Workspace → quản lý Thú cưng (`/pets`), Sức khỏe & Tiêm phòng (`/pets/{id}/health`), Lịch chăm sóc & Smart Time Slot (`/care-tasks`), Nhật ký chăm sóc (`/care-journal`), Nhắc nhở (`/reminders`) và Chi phí (`/expenses`).
- **Chủ / Nhân viên Pet Shop (`PET_SHOP`):** Chuyển sang Workspace Pet Shop → quản lý Khách hàng (`/shop/customers`), Thú cưng dịch vụ (`/shop/pets`), Nhân viên (`/shop/employees`), Ca làm việc (`/shop/shifts`), Danh mục dịch vụ (`/shop/catalog`), Lịch hẹn & thực hiện quy trình (`/shop/appointments`) và Nhật ký tổ chức (`/shop/audit-logs`).
- **Quản trị viên hệ thống (`ROLE_ADMIN`):** Truy cập `/admin` để giám sát Dashboard, quản lý Người dùng, Tổ chức, Vai trò & Phân quyền động, Danh mục hệ thống, Thú cưng, Nhật ký hoạt động và Giám sát hệ thống (`/admin/monitoring`).
