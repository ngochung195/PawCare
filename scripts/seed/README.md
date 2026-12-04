# PawCare Seed Data & Quy định cập nhật liên tục (Từ Prompt 12 trở đi)

## 1. Kiến trúc dữ liệu & Cơ chế lưu trữ chính thức
- **Database:** MySQL 8.0 (Local & Render/Aiven Production; ưu tiên viết SQL chuẩn ANSI để dễ tương thích nếu chuyển sang PostgreSQL).
- **Schema & RBAC gốc:** Flyway quản lý tự động trong `src/main/resources/db/migration/` (hiện tại đến `V27`).
- **Incremental Seed Data (chỉ lưu Local, đã loại trừ trong `.gitignore` – không commit lên Git):** Thư mục `scripts/seed/`, đặt tên theo thứ tự `demo-enrichment-v<prompt>.sql`. Trên Git chỉ theo dõi tài liệu `README.md` và các script runner (`.ps1`).
- **Runner chính thức:** `scripts/run-demo-enrichment.ps1` — tự động chạy tất cả file `scripts/seed/demo-enrichment-*.sql` theo thứ tự tên file.
- **Backup / Import toàn bộ Local DB (không commit lên Git):** `scripts/export-local-db.ps1` + `scripts/import-data.ps1` (lưu tại `local-db/pawcare-db/`, đã loại trừ trong `.gitignore`).

## 2. Sổ theo dõi phiên bản Seed Data (Seed Ledger)

| Phiên bản | File | Phạm vi dữ liệu bổ sung | Phụ thuộc trước đó |
|---|---|---|---|
| **v11** (Prompt 11.1) | `scripts/seed/demo-enrichment-v11.sql` | Sửa thiếu `organization_member_roles`; 1 Pet Shop `PS-PETSPA` (*Pet Salon & Spa*); 3 thành viên Pet Shop (tái sử dụng user cũ); 10 Customer (2 liên kết User, 8 độc lập, 9 `ACTIVE` + 1 `INACTIVE`); 6 Shop Pet; 3 Invite Codes (`ACTIVE`/`EXPIRED`/`REVOKED`); 2 Join Requests (`PENDING`/`REJECTED`). | Flyway `V1`–`V16` + dữ liệu User/Household gốc |
| **v12** (Prompt 12) | `scripts/seed/demo-enrichment-v12.sql` | Đảm bảo toàn bộ Pet hiện có đều có `pet_ownerships`; bổ sung 1 Pet thuộc `ORGANIZATION` (`Bánh Mì` – `PS-PETSPA`) và 1 Pet có **lịch sử chuyển chủ** (`Sữa`: `ORGANIZATION PS-PETSPA` → `CUSTOMER Đặng Mỹ Linh`, gồm 1 bản ghi lịch sử đã đóng `end_at` + 1 bản ghi chủ mới đang hoạt động). | Flyway `V17` + `v11` |
| **v13** (Prompt 13) | `scripts/seed/demo-enrichment-v13.sql` | Đảm bảo toàn bộ Pet hiện có đều có `organization_pet_links` (`MANAGED_BY_HOUSEHOLD`/`FULL`, `SERVICED_BY_SHOP`/`SERVICE_BASIC`, `OWNED_BY_RETAIL`/`FULL`); bổ sung 1 liên kết xuyên tổ chức `ACTIVE` (Pet thuộc Household sử dụng dịch vụ tại `PS-PETSPA` kèm dị ứng & lưu ý chia sẻ có kiểm soát) và 1 liên kết lịch sử `INACTIVE` đã ngừng (`ended_at`). | Flyway `V18` + `v12` |
| **v14** (Prompt 14) | `scripts/seed/demo-enrichment-v14.sql` | Bổ sung 5 hồ sơ nhân viên cho `PS-PETSPA`: 2 nhân viên liên kết tài khoản User & `organization_member` kế thừa từ `v11` (`NV-001`, `NV-002`), 2 nhân viên độc lập chưa có tài khoản (`NV-003` `ACTIVE`, `NV-004` `ON_LEAVE`), và 1 nhân viên đã nghỉ việc (`NV-005` `RESIGNED` có `resigned_at`). | Flyway `V19` + `v11` |
| **v15** (Prompt 15) | `scripts/seed/demo-enrichment-v15.sql` | Bổ sung 3 mẫu ca cho `PS-PETSPA` (`Ca sáng`, `Ca chiều`, `Ca trực đêm` qua ngày) và 6 lịch phân công cho `NV-001`..`NV-003` trải đủ 5 trạng thái (`COMPLETED`, `WORKING`, `SCHEDULED` ngày & qua đêm, `OFF`, `ABSENT`). | Flyway `V20` + `v14` |
| **v16** (Prompt 16) | `scripts/seed/demo-enrichment-v16.sql` | Kế thừa 7 dịch vụ System Catalog (`V22`), bổ sung 4 dịch vụ cho `PS-PETSPA`: 2 bản tùy chỉnh từ hệ thống (`PS-BATH-HERB`, `PS-GROOM-PRO`), 1 dịch vụ riêng `ACTIVE` (`PS-COMBO-FULL`), và 1 dịch vụ `INACTIVE` (`PS-DYE-SEASON`). | Flyway `V22` + `v11` |
| **v17** (Prompt 17) | `scripts/seed/demo-enrichment-v17.sql` | Kế thừa 12 bước System Catalog (`V23`: 7 bước `SYS-BATH`, 3 bước `SYS-GROOM`, 2 bước `SYS-NAIL`); giữ `PS-GROOM-PRO` ở chế độ kế thừa trực tiếp không nhân bản; bổ sung 3 bước tùy chỉnh cho `PS-BATH-HERB` và 4 bước cho `PS-COMBO-FULL`. | Flyway `V23` + `v16` |
| **v18** (Prompt 18) | `scripts/seed/demo-enrichment-v18.sql` | Bổ sung 5 lịch hẹn đa dịch vụ cho `PS-PETSPA` (đủ trạng thái `COMPLETED`, `IN_PROGRESS`, `CONFIRMED`, `PENDING`, `CANCELLED`) cùng 9 bản ghi `appointment_tasks` snapshot kế thừa từ Customer, Pet và Catalog các phiên bản trước. | Flyway `V24` + `v17` |
| **v19** (Prompt 19) | `scripts/seed/demo-enrichment-v19.sql` | Phân công nhân viên (`appointment_staff`) cho các lịch hẹn kế thừa từ `v18`: `NV-001` (`PRIMARY` lịch hoàn thành & đang thực hiện), `NV-002` (`ASSISTANT` đa nhân viên & `PRIMARY` lịch đã xác nhận), và 1 bản ghi lịch sử đổi nhân viên `NV-003` (`UNASSIGNED` có `unassigned_at`); giữ lịch `PENDING` chưa phân công để kiểm thử phân công mới. | Flyway `V25` + `v14`, `v18` |
| **v20** (Prompt 20) | `scripts/seed/demo-enrichment-v20.sql` | Sao chép snapshot bước thực hiện (`care_step_instances`) cho các lịch hẹn kế thừa từ `v18` & `v17`: đủ 4 trạng thái (`COMPLETED`, `IN_PROGRESS`, `PENDING`, `SKIPPED` có duyệt quản lý) cùng 1 bước phát sinh `is_ad_hoc = TRUE` (*Gỡ rối lông vùng sau tai*). | Flyway `V26` + `v17`, `v18`, `v19` |
| **v21** (Prompt 21) | `scripts/seed/demo-enrichment-v21.sql` | Bổ sung 3 bản ghi ảnh chăm sóc (`care_photos`, `storage_provider = 'LOCAL'`, loại `BEFORE` và `AFTER`) gắn với lịch hẹn `COMPLETED` & `IN_PROGRESS` kế thừa từ `v18` và bước từ `v20`. | Flyway `V27` + `v18`, `v20` |
| **v22** (Prompt 22) | `scripts/seed/demo-enrichment-v22.sql` | Không tạo bảng mới; bổ sung thêm 1 lượt chăm sóc lịch sử `COMPLETED` (7 ngày trước) cho cùng Pet của khách `0903100001` (gồm task `SYS-BATH`, nhân viên `NV-002`, 7 bước hoàn thành và ảnh `BEFORE`/`AFTER`) để kiểm thử đa lượt trong **Pet Care History** & **Care Journal**. | `v18`, `v20`, `v21` |
| **v23+** (Từ Prompt 23) | `scripts/seed/demo-enrichment-v<N>.sql` | Bắt buộc bổ sung ngay trong mỗi Prompt tạo bảng/Entity/nghiệp vụ mới, kế thừa trực tiếp từ `v22` trở đi. | File Seed các Prompt trước |

## 3. Quy tắc bắt buộc cho mỗi Prompt từ Prompt 12 trở đi
Xem chi tiết đầy đủ tại **[AGENTS.md](../../AGENTS.md)**:
1. **Không tạo lại hoặc xóa dữ liệu cũ** (`v11` và dữ liệu người dùng hiện có).
2. **Idempotent 100%:** Mọi `INSERT` phải kiểm tra `WHERE NOT EXISTS` theo khóa nghiệp vụ ổn định (`email`, `code`, `(organization_id, phone)`...), **không hard-code ID tự tăng**.
3. **Kế thừa liên tục:** Liên kết bản ghi mới với các thực thể đã có (`PS-PETSPA`, `ngochung195@gmail.com`, `minhhuu2008@gmail.com`, `quochuy2006@gmail.com`, 10 Customer và 6 Shop Pet).
4. **Cập nhật đồng bộ:**
   - Thêm file `scripts/seed/demo-enrichment-v<N>.sql`.
   - Thêm dòng mới vào bảng **Seed Ledger** ở mục 2 file này.
   - Nếu có bảng mới, cập nhật danh sách `$orderedTables` trong `scripts/export-local-db.ps1`.
5. **Kiểm thử Idempotency:** Chạy `scripts/run-demo-enrichment.ps1` ít nhất 2 lần liên tiếp và xác nhận không trùng dữ liệu, không lỗi khóa ngoại.
6. **Báo cáo bắt buộc:** Đưa bảng `SEED DATA UPDATE REPORT` vào báo cáo kết thúc mỗi Prompt.

## 4. Cách chạy Seed trên Local
1. Đảm bảo `.env` có `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` (không commit `.env`).
2. Khởi động ứng dụng (`mvn spring-boot:run`) để Flyway áp dụng đủ migration mới nhất.
3. Chạy runner chính thức (an toàn khi chạy lại nhiều lần):
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\scripts\run-demo-enrichment.ps1
   ```
4. (Tùy chọn) Chạy 1 file Seed cụ thể:
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\scripts\run-demo-enrichment.ps1 -SeedFile demo-enrichment-v12.sql
   ```

## 5. Quy tắc đồng bộ lên Render / Production
**Tuyệt đối không tự ý ghi dữ liệu lên Render trong lúc phát triển Local.** Khi cần đồng bộ:
1. Kiểm tra dữ liệu hiện có trên Render và so sánh với Seed mới.
2. Backup Database Production trước khi thay đổi.
3. Trình bày kế hoạch đồng bộ và chờ xác nhận từ chủ dự án.
4. Sau khi được xác nhận, thiết lập biến môi trường tạm trong phiên terminal (`TARGET_DB_HOST`, `TARGET_DB_PORT`, `TARGET_DB_NAME`, `TARGET_DB_USERNAME`, `TARGET_DB_PASSWORD`, `TARGET_DB_SSL_MODE=REQUIRED`) và chạy với `-UseTargetEnv`.
