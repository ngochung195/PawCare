# PawCare Seed Data, Phân Loại Dữ Liệu & Hướng Dẫn Đồng Bộ Database

> Tài liệu chuẩn hóa sau **Prompt 26 – Data Reconciliation, Seed Data Finalization & Database Sync Package** (cập nhật đến **Flyway `V30`** và **18 file Incremental Seed `v11`–`v23`**).

---

## 1. Kiến trúc dữ liệu & Cơ chế quản lý chính thức

- **Hệ quản trị CSDL:** MySQL 8.0 (`utf8mb4`), tổng cộng **40 bảng** (`39` bảng nghiệp vụ + `flyway_schema_history`).
- **Schema & System Data (bắt buộc trên mọi môi trường):** Quản lý tự động bởi **Flyway** trong `src/main/resources/db/migration/` (`V1`–`V30`). Khi khởi động trên một Database trống hoàn toàn, Flyway tự tạo đủ schema và toàn bộ **System Data** để ứng dụng vận hành bình thường mà **không cần Demo Data**.
- **Incremental Demo Seed Data (chỉ lưu Local, đã loại trừ trong `.gitignore`):** Thư mục `scripts/seed/`, gồm 18 file SQL tích lũy idempotent đặt tên theo thứ tự `demo-enrichment-v<prompt>.sql`. Trên Git chỉ theo dõi tài liệu `README.md` và các script runner (`.ps1`), **tuyệt đối không commit file `.sql` seed**.
- **Runner Seed chính thức:** `scripts/run-demo-enrichment.ps1` — chạy lần lượt toàn bộ `scripts/seed/demo-enrichment-*.sql` theo thứ tự tăng dần trên Local DB (đọc `.env`), dừng ngay khi gặp lỗi, và yêu cầu đồng thời `-UseTargetEnv -ConfirmTarget` nếu muốn nhắm tới DB từ xa.
- **Backup & Import Database (chỉ lưu Local, gitignored):** `scripts/export-local-db.ps1` xuất toàn bộ 39 bảng đúng thứ tự phụ thuộc khóa ngoại vào `local-db/pawcare-db/` (tự động lưu snapshot timestamp vào `local-db/backups/pawcare-db-YYYYMMDD-HHmmss/` trước khi cập nhật); `scripts/import-data.ps1` hỗ trợ `-DryRun` và kiểm tra xung đột NULL-safe trước khi import.

---

## 2. Phân loại 4 nhóm dữ liệu (Data Classification)

| Nhóm dữ liệu | Phạm vi bảng / tài nguyên | Nguồn khởi tạo | Môi trường Local | Đưa lên GitHub? | Đồng bộ lên Production (Render)? |
|---|---|---|---|---|---|
| **1. System Data** *(Bắt buộc)* | `roles` (6 vai trò bảo vệ: `HH_OWNER`, `HH_MEMBER`, `SHOP_OWNER`, `SHOP_MANAGER`, `SHOP_STAFF`, `SHOP_RECEPTIONIST`), `permissions` (24 quyền), `role_permissions` (81 ánh xạ), System `care_task_catalog` (`organization_id IS NULL`: 11 dịch vụ `SYS-*` & `HH-*`), System `care_task_step_templates` | **Flyway Migration** (`V12`, `V21`, `V22`, `V23`, `V28`) | Có (tự động khi boot) | **Có** (qua Flyway SQL) | **Bắt buộc** (Flyway tự chạy khi ứng dụng khởi động) |
| **2. Demo Data** *(Tùy chọn)* | `PS-PETSPA`, `CozyHouse`, tài khoản/thành viên mẫu, 10 Customer, 12 Pet + `pet_ownerships` + `organization_pet_links`, 5 nhân viên, ca làm việc, lịch hẹn, lịch chăm sóc Household, checklist, ảnh minh họa (`seed-v21/`, `seed-v22_7/`, `seed-v22_8/`), 15 Audit Logs | **Seed SQL tích lũy** (`scripts/seed/demo-enrichment-v11.sql` .. `v23.sql`) | Có (chạy qua `run-demo-enrichment.ps1`) | **Không** (chặn bởi `.gitignore`) | **Tùy chọn có kiểm soát** — chỉ nạp sau khi backup & được phê duyệt ở bước Release |
| **3. Local Test Data** *(Chỉ Local)* | Các bản ghi thử nghiệm thủ công trên Local (ví dụ 4 Household trạng thái `ARCHIVED` như `HH-000001`, `HH-000002`, `HH-000004`, `HH-000005`, ảnh người dùng tự tải lên trong `uploads-private/hh-care/`) | Thao tác UI/Test thủ công trên Local | Có (giữ nguyên, không xóa) | **Không** | **Không bao giờ** đồng bộ lên Production |
| **4. Sensitive Data** *(Bảo mật)* | `.env`, `local.env`, mật khẩu DB, `local-db/` (chứa hash mật khẩu thật & dữ liệu export), `scripts/seed/*.sql`, `uploads/`, `uploads-private/`, file log | Cấu hình môi trường & runtime | Có trên máy cục bộ | **Tuyệt đối không** (chặn bởi `.gitignore`) | Cấu hình riêng trên **Render Environment Variables** & **Render Persistent Disk** |

---

## 3. Sổ theo dõi phiên bản Seed Data (Seed Ledger)

| Phiên bản | Nguồn / File | Phạm vi dữ liệu bổ sung | Phụ thuộc trước đó |
|---|---|---|---|
| **V1–V27** | `src/main/resources/db/migration/V1..V27` (Flyway) | Schema cốt lõi & Multi-Organization; khởi tạo System Data (`roles`, `permissions`, `role_permissions`, 7 System Catalog `SYS-*`, 12 System Step Templates). | — |
| **v11** (Prompt 11.1) | `scripts/seed/demo-enrichment-v11.sql` | Bổ sung `organization_member_roles` còn thiếu; Pet Shop `PS-PETSPA` (*Pet Salon & Spa*); 3 thành viên Pet Shop (tái sử dụng user cũ); 10 Customer (2 liên kết User, 8 độc lập, 9 `ACTIVE` + 1 `INACTIVE`); 6 Shop Pet; 3 Invite Codes (`ACTIVE`/`EXPIRED`/`REVOKED`); 2 Join Requests (`PENDING`/`REJECTED`). | Flyway `V1`–`V16` + User/Household gốc |
| **v12** (Prompt 12) | `scripts/seed/demo-enrichment-v12.sql` | Đảm bảo toàn bộ Pet có `pet_ownerships`; bổ sung Pet thuộc `ORGANIZATION` (`Bánh Mì` – `PS-PETSPA`) và Pet có lịch sử chuyển chủ (`Sữa`: `ORGANIZATION PS-PETSPA` → `CUSTOMER Đặng Mỹ Linh`). | Flyway `V17` + `v11` |
| **v13** (Prompt 13) | `scripts/seed/demo-enrichment-v13.sql` | Đảm bảo toàn bộ Pet có `organization_pet_links`; bổ sung 1 liên kết xuyên tổ chức `ACTIVE` (Pet Household dùng dịch vụ tại `PS-PETSPA` kèm chia sẻ dị ứng/lưu ý có kiểm soát) và 1 liên kết lịch sử `INACTIVE`. | Flyway `V18` + `v12` |
| **v14** (Prompt 14) | `scripts/seed/demo-enrichment-v14.sql` | Bổ sung 5 hồ sơ nhân viên `PS-PETSPA`: `NV-001`, `NV-002` (liên kết tài khoản User), `NV-003` (`ACTIVE` độc lập), `NV-004` (`ON_LEAVE`), `NV-005` (`RESIGNED` có `resigned_at`). | Flyway `V19` + `v11` |
| **v15** (Prompt 15) | `scripts/seed/demo-enrichment-v15.sql` | Bổ sung 3 mẫu ca (`Ca sáng`, `Ca chiều`, `Ca trực đêm` qua ngày) và 6 lịch phân công trải đủ 5 trạng thái (`COMPLETED`, `WORKING`, `SCHEDULED`, `OFF`, `ABSENT`). | Flyway `V20` + `v14` |
| **v16** (Prompt 16) | `scripts/seed/demo-enrichment-v16.sql` | Kế thừa 7 dịch vụ System Catalog (`V22`), bổ sung 4 dịch vụ riêng cho `PS-PETSPA`: `PS-BATH-HERB`, `PS-GROOM-PRO`, `PS-COMBO-FULL` (`ACTIVE`) và `PS-DYE-SEASON` (`INACTIVE`). | Flyway `V22` + `v11` |
| **v17** (Prompt 17) | `scripts/seed/demo-enrichment-v17.sql` | Kế thừa 12 bước System Catalog (`V23`); giữ `PS-GROOM-PRO` kế thừa trực tiếp; bổ sung 3 bước tùy chỉnh cho `PS-BATH-HERB` và 4 bước cho `PS-COMBO-FULL`. | Flyway `V23` + `v16` |
| **v18** (Prompt 18) | `scripts/seed/demo-enrichment-v18.sql` | Bổ sung 5 lịch hẹn đa dịch vụ cho `PS-PETSPA` (đủ trạng thái `COMPLETED`, `IN_PROGRESS`, `CONFIRMED`, `PENDING`, `CANCELLED`) cùng 9 bản ghi `appointment_tasks` snapshot. | Flyway `V24` + `v17` |
| **v19** (Prompt 19) | `scripts/seed/demo-enrichment-v19.sql` | Phân công nhân viên (`appointment_staff`) cho các lịch hẹn `v18`: `NV-001` (`PRIMARY`), `NV-002` (`ASSISTANT` & `PRIMARY`), `NV-003` (`UNASSIGNED` lịch sử); giữ lịch `PENDING` chưa phân công. | Flyway `V25` + `v14`, `v18` |
| **v20** (Prompt 20) | `scripts/seed/demo-enrichment-v20.sql` | Snapshot bước thực hiện (`care_step_instances`) đủ 4 trạng thái (`COMPLETED`, `IN_PROGRESS`, `PENDING`, `SKIPPED` có duyệt) + 1 bước phát sinh `is_ad_hoc = TRUE`. | Flyway `V26` + `v17`, `v18`, `v19` |
| **v21** (Prompt 21) | `scripts/seed/demo-enrichment-v21.sql` | Bổ sung 3 ảnh chăm sóc (`care_photos`, `LOCAL`, `BEFORE`/`AFTER`) gắn với lịch hẹn `COMPLETED` & `IN_PROGRESS` (tệp thật tại `uploads-private/seed-v21/`). | Flyway `V27` + `v18`, `v20` |
| **v22** (Prompt 22) | `scripts/seed/demo-enrichment-v22.sql` | Bổ sung 1 lượt chăm sóc lịch sử `COMPLETED` (7 ngày trước) cho Pet khách `0903100001` kèm 7 bước hoàn thành và ảnh `BEFORE`/`AFTER` để kiểm thử Pet Care History & Care Journal. | `v18`, `v20`, `v21` |
| **V28** (Prompt 22.2.2) | `V28__upgrade_household_care_schedule_multi_items.sql` (Flyway) | Bổ sung `audience_scope` trên `care_task_catalog`; thêm 4 System Catalog Household (`HH-FEED`, `HH-WALK`, `HH-CLEAN`, `HH-MED`) kèm bước mặc định; tạo `care_task_items` và backfill an toàn. | Flyway `V27` |
| **v22_3** (Prompt 22.2.3) | `scripts/seed/demo-enrichment-v22_3.sql` | Bổ sung 2 lịch chăm sóc Household đa công việc (3 công việc 85 phút lặp tuần & 2 công việc 45 phút lặp ngày) cùng 5 `care_task_items`. | Flyway `V28` + `v22` |
| **v22_5** (Prompt 22.2.5) | `scripts/seed/demo-enrichment-v22_5.sql` | Hoàn thiện bộ mẫu 1 / 2 / 3 công việc cho Household của `ngochung195@gmail.com` (`HH-MED` 10 phút và `HH-CLEAN + HH-FEED` 35 phút). | Flyway `V28` + `v22_3` |
| **v22_6** (Prompt 22.3.5) | `scripts/seed/demo-enrichment-v22_6.sql` | Bổ sung 12 lịch chăm sóc & 24 `care_task_items` trong `CozyHouse` (`Kẹo` & `Mimi`) phục vụ Smart Time Slot Picker (đủ trạng thái `COMPLETED`/`MISSED`/`CANCELLED` và lịch lặp `DAILY`/`WEEKLY`/`CUSTOM_DAYS`). | Flyway `V28` + `v22_5` |
| **V29** (Prompt 22.4.2) | `V29__create_care_task_steps_and_photos.sql` (Flyway) | Tạo bảng `care_task_steps`, `care_task_photos`, thêm `steps_summary_snapshot` trên `care_logs`, backfill bước mặc định cho các lịch `PENDING`. | Flyway `V28` |
| **v22_7** (Prompt 22.4.6) | `scripts/seed/demo-enrichment-v22_7.sql` | Bổ sung dữ liệu Checklist & Ảnh minh chứng trên `CozyHouse` (`Kẹo` — tệp thật tại `uploads-private/seed-v22_7/`). | Flyway `V29` + `v22_6` |
| **v22_8** (Prompt 22.5.5) | `scripts/seed/demo-enrichment-v22_8.sql` | Bổ sung 3 kịch bản Care Journal trên `CozyHouse`: đa hạng mục 2 thành viên phối hợp cho `Mimi` (`uploads-private/seed-v22_8/`), lịch cũ không checklist/ảnh, và lịch `MISSED` cho `Kẹo`. | Flyway `V29` + `v22_7` |
| **V30** (Prompt 23) | `V30__extend_admin_audit_logs_multi_org.sql` (Flyway) | Mở rộng `admin_audit_logs` hỗ trợ Multi-Organization (`organization_id`, `before_snapshot`, `after_snapshot`, `action VARCHAR(80)` + 3 composite index). | Flyway `V29` |
| **v23** (Prompt 23) | `scripts/seed/demo-enrichment-v23.sql` | Backfill `organization_id` cho log cũ và bổ sung 6 bản ghi mẫu Multi-Organization Audit Log cho `PS-PETSPA` kèm snapshot Trước/Sau sạch. | Flyway `V30` + `v22_8` |
| **Prompt 24–26** | *(Không tạo bảng mới / không tạo file SQL mới)* | Prompt 24 (Admin Console) tái sử dụng toàn bộ dữ liệu hiện có; Prompt 25 (QA/Security) & Prompt 26 (Data Reconciliation) xác nhận toàn vẹn dữ liệu, không tạo trùng lặp. | `V30` + `v23` |

---

## 4. Hướng dẫn sử dụng trên môi trường Local

### 4.1. Chạy toàn bộ Seed tích lũy (Idempotent)
1. Đảm bảo `.env` có `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` (không commit `.env`).
2. Khởi động ứng dụng (`mvn spring-boot:run`) để Flyway áp dụng đủ migration `V1`–`V30`.
3. Chạy runner chính thức (có thể chạy lặp lại nhiều lần, không tạo bản ghi trùng):
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\scripts\run-demo-enrichment.ps1
   ```
4. Chạy riêng 1 file Seed cụ thể (tùy chọn):
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\scripts\run-demo-enrichment.ps1 -SeedFile demo-enrichment-v23.sql
   ```

### 4.2. Sao lưu & Phục hồi Database Local
- **Xuất toàn bộ 39 bảng Local DB (tự động lưu snapshot timestamp bản cũ tại `local-db/backups/`):**
  ```powershell
  powershell -ExecutionPolicy Bypass -File .\scripts\export-local-db.ps1
  ```
- **Kiểm tra trước khi phục hồi/import vào một DB đích (`-DryRun`, không ghi dữ liệu):**
  ```powershell
  $env:TARGET_DB_HOST="127.0.0.1"; $env:TARGET_DB_PORT="3306"; $env:TARGET_DB_NAME="<db_dich>"; $env:TARGET_DB_USERNAME="<user>"; $env:TARGET_DB_PASSWORD="<pass>"
  powershell -ExecutionPolicy Bypass -File .\scripts\import-data.ps1 -DryRun
  ```
- **Import chính thức (chỉ chạy sau khi `-DryRun` báo 0 xung đột):**
  ```powershell
  powershell -ExecutionPolicy Bypass -File .\scripts\import-data.ps1
  Remove-Item Env:TARGET_DB_HOST, Env:TARGET_DB_PORT, Env:TARGET_DB_NAME, Env:TARGET_DB_USERNAME, Env:TARGET_DB_PASSWORD, Env:TARGET_DB_SSL_MODE -ErrorAction SilentlyContinue
  ```

---

## 5. Chuẩn bị đồng bộ Production (Render) & Cấu hình Storage

> **Quy tắc bắt buộc:** Tuyệt đối **không** tự ý chạy Seed, không ghi đè dữ liệu Production, và không đẩy dữ liệu Local Test (`HH-000002 dgf`, các Household `ARCHIVED` thử nghiệm) lên Render.

### Checklist bắt buộc trước khi thực hiện đồng bộ ở bước Release:
1. **Kiểm tra & Backup Production DB:** Chụp bản backup đầy đủ Database Production trên nhà cung cấp (Aiven/MySQL) trước khi thực hiện bất kỳ thay đổi nào.
2. **Triển khai mã nguồn & để Flyway tự chạy `V1`–`V30`:** Xác nhận toàn bộ **System Data** (`roles`, `permissions`, `role_permissions`, System `care_task_catalog`, System `care_task_step_templates`) đã có đủ và ứng dụng khởi động sạch.
3. **Đối chiếu dữ liệu hiện có trên Production:** Kiểm tra xem Production đã có tài khoản/tổ chức thật nào chưa; tuyệt đối không dùng `import-data.ps1` ghi đè khi ID xung đột.
4. **Quyết định có nạp Demo Data hay không (chờ chủ dự án phê duyệt):**
   - Nếu Production chỉ chạy dữ liệu thật: **không chạy Seed Demo**.
   - Nếu cần nạp Demo Data có chọn lọc: chỉ nạp sau khi được xác nhận, thiết lập `TARGET_DB_*` tạm thời trong phiên terminal và chạy rõ ràng với `-UseTargetEnv -ConfirmTarget`.
5. **Xác minh tài khoản quản trị & hậu kiểm:** Kiểm tra tài khoản `ROLE_ADMIN`, thử đăng nhập, kiểm tra log ứng dụng và xóa toàn bộ biến `TARGET_DB_*` khỏi phiên terminal.

### Cấu hình Storage khuyến nghị trên Production (Render)
- `STORAGE_PROVIDER=LOCAL` (hoặc nhà cung cấp Object Storage khi mở rộng).
- Gắn **Render Persistent Disk** (ví dụ mount tại `/var/data/pawcare`) và cấu hình Environment Variables trên Render Dashboard:
  - `UPLOAD_DIR=/var/data/pawcare/uploads`
  - `PRIVATE_UPLOAD_DIR=/var/data/pawcare/uploads-private`
  - `MAX_PHOTO_SIZE_BYTES=5242880`
  - `SPRING_SERVLET_MULTIPART_MAX_FILE_SIZE=5MB`
  - `SPRING_SERVLET_MULTIPART_MAX_REQUEST_SIZE=6MB`

---

## 6. Quy tắc cập nhật Seed Data cho các Prompt tiếp theo
Xem đầy đủ tại **[AGENTS.md](../../AGENTS.md)**:
1. Không xóa hoặc sửa các Flyway Migration đã áp dụng (`V1`–`V30`) và không reset dữ liệu cũ.
2. Mọi file `demo-enrichment-v<N>.sql` mới phải **100% idempotent** (`WHERE NOT EXISTS` theo khóa nghiệp vụ ổn định, không hard-code ID tự tăng).
3. Nếu thêm bảng mới, cập nhật danh sách `$orderedTables` trong `scripts/export-local-db.ps1` theo đúng thứ tự phụ thuộc khóa ngoại và cập nhật bảng **Seed Ledger** ở mục 3 file này.
4. Luôn kiểm thử chạy `run-demo-enrichment.ps1` **ít nhất 2 lần liên tiếp** và báo cáo bảng `SEED DATA UPDATE REPORT`.
