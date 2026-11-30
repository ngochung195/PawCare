# PAWCARE – THIẾT KẾ DATABASE & KIẾN TRÚC BACKEND

- **Dự án:** PawCare – *A Shared Care Journey for Every Pet.*
- **Phiên bản tài liệu:** 1.0 (Prompt 2 – Database Design & Backend Architecture)
- **Cơ sở tham chiếu:** [01-business-analysis-and-specification.md](file:///d:/PawCare/docs/01-business-analysis-and-specification.md)
- **Công nghệ:** Java 17, Spring Boot, Spring MVC, Spring Data JPA / Hibernate, Spring Security (Session-based), Thymeleaf, MySQL 8.x, Maven, Jakarta Validation, Spring Scheduling, JUnit 5, Mockito.
- **Kiến trúc:** Modular Monolith + Layered Architecture.
- **Phạm vi:** Thiết kế cơ sở dữ liệu và kiến trúc Backend chi tiết. Chưa triển khai mã nguồn.

---

## 1. ERD (Entity Relationship Diagram)

> **Quyết định gộp/tách bảng:**
> - **Không tách bảng `roles` riêng:** Vai trò toàn hệ thống của PawCare cố định 2 mức (`USER`, `ADMIN`) và mỗi user có 1 system role, do đó lưu trực tiếp cột `role` (`VARCHAR(20)`) trên bảng `users` giúp tránh join thừa mà vẫn đáp ứng đầy đủ Spring Security RBAC.
> - **Giữ đủ 12 bảng cốt lõi:** `users`, `households`, `household_members`, `household_invitations`, `pets`, `health_records`, `vaccinations`, `care_tasks`, `care_logs`, `reminders`, `notifications`, `expenses`.

```mermaid
erDiagram
    USERS ||--o{ HOUSEHOLD_MEMBERS : "joins"
    HOUSEHOLDS ||--o{ HOUSEHOLD_MEMBERS : "has"
    HOUSEHOLDS ||--o{ HOUSEHOLD_INVITATIONS : "sends"
    USERS ||--o{ HOUSEHOLD_INVITATIONS : "invites"
    HOUSEHOLDS ||--o{ PETS : "owns"
    PETS ||--o{ HEALTH_RECORDS : "has"
    USERS ||--o{ HEALTH_RECORDS : "records"
    PETS ||--o{ VACCINATIONS : "receives"
    USERS ||--o{ VACCINATIONS : "records"
    HOUSEHOLDS ||--o{ CARE_TASKS : "manages"
    PETS ||--o{ CARE_TASKS : "requires"
    USERS ||--o{ CARE_TASKS : "assigned_to"
    USERS ||--o{ CARE_TASKS : "creates"
    CARE_TASKS ||--o{ CARE_LOGS : "produces"
    PETS ||--o{ CARE_LOGS : "tracked_in"
    USERS ||--o{ CARE_LOGS : "performed_by"
    HOUSEHOLDS ||--o{ REMINDERS : "scopes"
    USERS ||--o{ REMINDERS : "targets"
    USERS ||--o{ NOTIFICATIONS : "receives"
    HOUSEHOLDS ||--o{ NOTIFICATIONS : "relates_to"
    REMINDERS ||--o| NOTIFICATIONS : "triggers"
    HOUSEHOLDS ||--o{ EXPENSES : "tracks"
    PETS ||--o{ EXPENSES : "incurs"
    USERS ||--o{ EXPENSES : "records"

    USERS {
        bigint id PK
        varchar email UK
        varchar password_hash
        varchar full_name
        varchar phone
        varchar avatar_url
        varchar role
        varchar status
        timestamp created_at
        timestamp updated_at
    }

    HOUSEHOLDS {
        bigint id PK
        varchar name
        varchar description
        varchar status
        bigint created_by FK
        timestamp archived_at
        timestamp created_at
        timestamp updated_at
    }

    HOUSEHOLD_MEMBERS {
        bigint id PK
        bigint household_id FK
        bigint user_id FK
        varchar role
        varchar status
        timestamp joined_at
        timestamp left_at
        timestamp created_at
        timestamp updated_at
    }

    HOUSEHOLD_INVITATIONS {
        bigint id PK
        bigint household_id FK
        varchar invited_email
        varchar invited_role
        varchar token UK
        varchar status
        bigint invited_by FK
        timestamp expires_at
        timestamp responded_at
        varchar pending_email
        timestamp created_at
        timestamp updated_at
    }

    PETS {
        bigint id PK
        bigint household_id FK
        varchar name
        varchar avatar_url
        varchar species
        varchar breed
        varchar gender
        date birth_date
        decimal weight_kg
        varchar coat_color
        text notes
        varchar status
        timestamp archived_at
        timestamp created_at
        timestamp updated_at
    }

    HEALTH_RECORDS {
        bigint id PK
        bigint household_id FK
        bigint pet_id FK
        varchar record_type
        varchar title
        text description
        varchar source_type
        varchar source_name
        date visit_date
        date follow_up_date
        timestamp recorded_at
        bigint created_by FK
        timestamp created_at
        timestamp updated_at
    }

    VACCINATIONS {
        bigint id PK
        bigint household_id FK
        bigint pet_id FK
        varchar vaccine_name
        date vaccinated_date
        date next_due_date
        varchar clinic_name
        varchar batch_number
        varchar source_type
        text notes
        bigint created_by FK
        timestamp created_at
        timestamp updated_at
    }

    CARE_TASKS {
        bigint id PK
        bigint household_id FK
        bigint pet_id FK
        varchar title
        varchar task_type
        text instructions
        varchar recurrence_type
        int recurrence_interval
        varchar days_of_week
        date start_date
        date end_date
        time scheduled_time
        int remind_before_minutes
        bigint assigned_to FK
        varchar status
        bigint created_by FK
        timestamp created_at
        timestamp updated_at
    }

    CARE_LOGS {
        bigint id PK
        bigint household_id FK
        bigint care_task_id FK
        bigint pet_id FK
        date occurrence_date
        timestamp scheduled_at
        varchar task_title_snapshot
        varchar task_type_snapshot
        varchar status
        bigint performed_by FK
        timestamp performed_at
        text notes
        timestamp created_at
        timestamp updated_at
    }

    REMINDERS {
        bigint id PK
        bigint household_id FK
        bigint recipient_user_id FK
        varchar source_type
        bigint source_id
        date occurrence_date
        timestamp trigger_at
        varchar dedup_key UK
        varchar status
        timestamp sent_at
        timestamp created_at
        timestamp updated_at
    }

    NOTIFICATIONS {
        bigint id PK
        bigint user_id FK
        bigint household_id FK
        bigint reminder_id FK
        varchar type
        varchar title
        text message
        varchar target_url
        varchar dedup_key UK
        varchar status
        timestamp read_at
        timestamp created_at
        timestamp updated_at
    }

    EXPENSES {
        bigint id PK
        bigint household_id FK
        bigint pet_id FK
        varchar category
        decimal amount
        date expense_date
        varchar description
        bigint recorded_by FK
        timestamp deleted_at
        timestamp created_at
        timestamp updated_at
    }
```

---

## 2. Data Dictionary

Tất cả các bảng sử dụng Engine `InnoDB`, Charset `utf8mb4`, Collation `utf8mb4_unicode_ci`.

### 2.1. Bảng `users`
- **Mục đích:** Lưu thông tin tài khoản người dùng, thông tin xác thực và phân quyền toàn hệ thống (`USER`, `ADMIN`).

| Cột | Kiểu dữ liệu MySQL | Null | Default | Ràng buộc / Ghi chú |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | NOT NULL | AUTO_INCREMENT | **PK** |
| `email` | `VARCHAR(255)` | NOT NULL | — | **UNIQUE** (`uk_users_email`), lưu chữ thường chuẩn hóa |
| `password_hash` | `VARCHAR(255)` | NOT NULL | — | Băm BCrypt |
| `full_name` | `VARCHAR(120)` | NOT NULL | — | |
| `phone` | `VARCHAR(20)` | NULL | NULL | |
| `avatar_url` | `VARCHAR(500)` | NULL | NULL | Đường dẫn ảnh cục bộ đã kiểm duyệt |
| `role` | `VARCHAR(20)` | NOT NULL | `'USER'` | Giá trị: `USER`, `ADMIN` |
| `status` | `VARCHAR(20)` | NOT NULL | `'ACTIVE'` | Giá trị: `ACTIVE`, `LOCKED` |
| `created_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP` | Audit |
| `updated_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Audit |

- **Index:** `uk_users_email (email)`, `idx_users_status (status)`.
- **Quy tắc xóa/cập nhật:** Không hard-delete user đã có lịch sử; Admin chỉ khóa tài khoản (`status = 'LOCKED'`). Các FK trỏ về `users.id` dùng `ON DELETE RESTRICT` (trừ `assigned_to` có thể `SET NULL`).

---

### 2.2. Bảng `households`
- **Mục đích:** Đại diện cho một hộ gia đình / nhóm chăm sóc chung. Là ranh giới cô lập dữ liệu (tenant boundary) của toàn hệ thống.

| Cột | Kiểu dữ liệu MySQL | Null | Default | Ràng buộc / Ghi chú |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | NOT NULL | AUTO_INCREMENT | **PK** |
| `name` | `VARCHAR(120)` | NOT NULL | — | Tên Household |
| `description` | `VARCHAR(500)` | NULL | NULL | Mô tả ngắn |
| `status` | `VARCHAR(20)` | NOT NULL | `'ACTIVE'` | Giá trị: `ACTIVE`, `ARCHIVED` |
| `created_by` | `BIGINT` | NOT NULL | — | **FK** → `users(id)` (`ON DELETE RESTRICT`) |
| `archived_at` | `TIMESTAMP` | NULL | NULL | Thời điểm lưu trữ |
| `created_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP` | Audit |
| `updated_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Audit |

- **Index:** `idx_households_created_by (created_by)`, `idx_households_status (status)`.
- **Quy tắc xóa/cập nhật:** Không xóa cứng Household đã có dữ liệu; chuyển `status = 'ARCHIVED'` và ghi `archived_at`.

---

### 2.3. Bảng `household_members`
- **Mục đích:** Bảng trung gian N–N giữa `users` và `households`, lưu vai trò (`OWNER` / `MEMBER`) và trạng thái tham gia.

| Cột | Kiểu dữ liệu MySQL | Null | Default | Ràng buộc / Ghi chú |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | NOT NULL | AUTO_INCREMENT | **PK** |
| `household_id` | `BIGINT` | NOT NULL | — | **FK** → `households(id)` (`ON DELETE RESTRICT`) |
| `user_id` | `BIGINT` | NOT NULL | — | **FK** → `users(id)` (`ON DELETE RESTRICT`) |
| `role` | `VARCHAR(20)` | NOT NULL | `'MEMBER'` | Giá trị: `OWNER`, `MEMBER` |
| `status` | `VARCHAR(20)` | NOT NULL | `'ACTIVE'` | Giá trị: `ACTIVE`, `LEFT`, `REMOVED` |
| `joined_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP` | Thời điểm tham gia gần nhất |
| `left_at` | `TIMESTAMP` | NULL | NULL | Thời điểm rời/bị xóa |
| `created_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP` | Audit |
| `updated_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Audit |

- **Unique Constraint:** `uk_hm_household_user (household_id, user_id)` — mỗi user có đúng 1 bản ghi membership cho mỗi household; nếu rời rồi tham gia lại qua lời mời mới thì kích hoạt lại (`status = 'ACTIVE'`, cập nhật `joined_at`, `left_at = NULL`).
- **Index:** `idx_hm_user_status (user_id, status)`, `idx_hm_household_role_status (household_id, role, status)` (phục vụ kiểm tra nhanh số lượng `OWNER` đang `ACTIVE`).
- **Quy tắc xóa/cập nhật:** Không hard-delete; chuyển trạng thái `LEFT` / `REMOVED`.

---

### 2.4. Bảng `household_invitations`
- **Mục đích:** Quản lý lời mời tham gia Household theo email, có mã token duy nhất, trạng thái và thời hạn.

| Cột | Kiểu dữ liệu MySQL | Null | Default | Ràng buộc / Ghi chú |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | NOT NULL | AUTO_INCREMENT | **PK** |
| `household_id` | `BIGINT` | NOT NULL | — | **FK** → `households(id)` (`ON DELETE RESTRICT`) |
| `invited_email` | `VARCHAR(255)` | NOT NULL | — | Email người được mời (chữ thường) |
| `invited_role` | `VARCHAR(20)` | NOT NULL | `'MEMBER'` | Giá trị: `MEMBER` (mặc định), `OWNER` |
| `token` | `VARCHAR(64)` | NOT NULL | — | **UNIQUE** (`uk_inv_token`), UUID/secure random |
| `status` | `VARCHAR(20)` | NOT NULL | `'PENDING'` | `PENDING`, `ACCEPTED`, `DECLINED`, `CANCELLED`, `EXPIRED` |
| `invited_by` | `BIGINT` | NOT NULL | — | **FK** → `users(id)` (`ON DELETE RESTRICT`) |
| `expires_at` | `TIMESTAMP` | NOT NULL | — | Mặc định `created_at + 7 days` |
| `responded_at` | `TIMESTAMP` | NULL | NULL | Thời điểm Accept/Decline/Cancel |
| `pending_email` | `VARCHAR(255)` | NULL | `GENERATED ALWAYS AS (IF(status='PENDING', invited_email, NULL)) STORED` | Cột sinh tự động để ép duy nhất lời mời `PENDING` trong MySQL 8 |
| `created_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP` | Audit |
| `updated_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Audit |

- **Unique Constraint:**
  - `uk_inv_token (token)`
  - `uk_inv_household_pending_email (household_id, pending_email)` — đảm bảo ở mức DB không thể tồn tại 2 lời mời `PENDING` trùng nhau cho cùng `(household_id, invited_email)`, trong khi vẫn giữ được lịch sử các lời mời đã `DECLINED`/`EXPIRED`/`CANCELLED`.
- **Index:** `idx_inv_email_status (invited_email, status)`, `idx_inv_status_expires (status, expires_at)`.
- **Quy tắc xóa/cập nhật:** Không hard-delete; chuyển trạng thái theo State Machine.

---

### 2.5. Bảng `pets`
- **Mục đích:** Lưu hồ sơ thú cưng thuộc duy nhất một Household tại một thời điểm.

| Cột | Kiểu dữ liệu MySQL | Null | Default | Ràng buộc / Ghi chú |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | NOT NULL | AUTO_INCREMENT | **PK** |
| `household_id` | `BIGINT` | NOT NULL | — | **FK** → `households(id)` (`ON DELETE RESTRICT`) |
| `name` | `VARCHAR(100)` | NOT NULL | — | Tên thú cưng |
| `avatar_url` | `VARCHAR(500)` | NULL | NULL | Ảnh đại diện |
| `species` | `VARCHAR(40)` | NOT NULL | — | Loài (vd: `DOG`, `CAT`, `BIRD`, `RABBIT`, `OTHER`) |
| `breed` | `VARCHAR(100)` | NULL | NULL | Giống |
| `gender` | `VARCHAR(20)` | NOT NULL | `'UNKNOWN'` | `MALE`, `FEMALE`, `UNKNOWN` |
| `birth_date` | `DATE` | NULL | NULL | Ngày sinh (không ở tương lai) |
| `weight_kg` | `DECIMAL(5,2)` | NULL | NULL | `CHECK (weight_kg IS NULL OR weight_kg > 0)` |
| `coat_color` | `VARCHAR(80)` | NULL | NULL | Màu lông |
| `notes` | `TEXT` | NULL | NULL | Ghi chú chung |
| `status` | `VARCHAR(20)` | NOT NULL | `'ACTIVE'` | `ACTIVE`, `ARCHIVED` |
| `archived_at` | `TIMESTAMP` | NULL | NULL | Thời điểm lưu trữ |
| `created_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP` | Audit |
| `updated_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Audit |

- **Index:** `idx_pets_household_status (household_id, status)`.
- **Quy tắc xóa/cập nhật:** Không hard-delete Pet đã có lịch sử; dùng cơ chế Archive (`status = 'ARCHIVED'`, `archived_at = NOW()`).

---

### 2.6. Bảng `health_records`
- **Mục đích:** Lưu lịch sử khám bệnh, dị ứng, bệnh nền và ghi chú sức khỏe theo dòng thời gian (Health Timeline). Không chẩn đoán, không kê đơn; luôn lưu rõ nguồn thông tin và thời điểm ghi nhận.

| Cột | Kiểu dữ liệu MySQL | Null | Default | Ràng buộc / Ghi chú |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | NOT NULL | AUTO_INCREMENT | **PK** |
| `household_id` | `BIGINT` | NOT NULL | — | **FK** → `households(id)` (`ON DELETE RESTRICT`) — hỗ trợ kiểm tra quyền & query Dashboard nhanh |
| `pet_id` | `BIGINT` | NOT NULL | — | **FK** → `pets(id)` (`ON DELETE RESTRICT`) |
| `record_type` | `VARCHAR(30)` | NOT NULL | — | `VET_VISIT`, `ALLERGY`, `CHRONIC_CONDITION`, `CARE_NOTE` |
| `title` | `VARCHAR(150)` | NOT NULL | — | Tiêu đề ngắn (vd: *Khám da liễu*, *Dị ứng thịt gà*) |
| `description` | `TEXT` | NOT NULL | — | Nội dung ghi nhận / hướng dẫn có sẵn từ bác sĩ |
| `source_type` | `VARCHAR(30)` | NOT NULL | `'OWNER'` | Nguồn thông tin: `VET_CLINIC`, `OWNER` |
| `source_name` | `VARCHAR(150)` | NULL | NULL | Tên phòng khám / bác sĩ cung cấp thông tin |
| `visit_date` | `DATE` | NOT NULL | — | Ngày khám hoặc ngày phát hiện/ghi nhận sự kiện |
| `follow_up_date` | `DATE` | NULL | NULL | Ngày tái khám dự kiến (nếu có → nguồn cho Reminder) |
| `recorded_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP` | Thời điểm ghi nhận vào hệ thống |
| `created_by` | `BIGINT` | NOT NULL | — | **FK** → `users(id)` (`ON DELETE RESTRICT`) |
| `created_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP` | Audit |
| `updated_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Audit |

- **Index:** `idx_hr_pet_visit_date (pet_id, visit_date DESC)`, `idx_hr_household_followup (household_id, follow_up_date)`, `idx_hr_pet_type (pet_id, record_type)`.
- **Quy tắc xóa/cập nhật:** Chỉ cho phép sửa/xóa khi Pet đang `ACTIVE` và user là thành viên `ACTIVE` của Household; khi xóa/sửa `follow_up_date`, tự động đồng bộ hủy/cập nhật Reminder liên quan.

---

### 2.7. Bảng `vaccinations`
- **Mục đích:** Quản lý sổ tiêm phòng và lịch tiêm nhắc lại cho từng thú cưng.

| Cột | Kiểu dữ liệu MySQL | Null | Default | Ràng buộc / Ghi chú |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | NOT NULL | AUTO_INCREMENT | **PK** |
| `household_id` | `BIGINT` | NOT NULL | — | **FK** → `households(id)` (`ON DELETE RESTRICT`) |
| `pet_id` | `BIGINT` | NOT NULL | — | **FK** → `pets(id)` (`ON DELETE RESTRICT`) |
| `vaccine_name` | `VARCHAR(150)` | NOT NULL | — | Tên vắc-xin (vd: *5 bệnh*, *Dại*) |
| `vaccinated_date` | `DATE` | NOT NULL | — | Ngày đã tiêm |
| `next_due_date` | `DATE` | NULL | NULL | Ngày tiêm nhắc dự kiến (`CHECK (next_due_date IS NULL OR next_due_date >= vaccinated_date)`) |
| `clinic_name` | `VARCHAR(150)` | NULL | NULL | Cơ sở/bác sĩ thực hiện |
| `batch_number` | `VARCHAR(80)` | NULL | NULL | Số lô vắc-xin (tùy chọn) |
| `source_type` | `VARCHAR(30)` | NOT NULL | `'VET_CLINIC'` | `VET_CLINIC`, `OWNER` |
| `notes` | `TEXT` | NULL | NULL | Phản ứng sau tiêm / ghi chú |
| `created_by` | `BIGINT` | NOT NULL | — | **FK** → `users(id)` (`ON DELETE RESTRICT`) |
| `created_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP` | Audit |
| `updated_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Audit |

- **Index:** `idx_vac_pet_date (pet_id, vaccinated_date DESC)`, `idx_vac_household_next_due (household_id, next_due_date)`.
- **Quy tắc xóa/cập nhật:** Nếu `next_due_date` thay đổi hoặc bản ghi bị xóa, đồng bộ hủy/tái tạo Reminder nguồn `VACCINATION`.

---

### 2.8. Bảng `care_tasks`
- **Mục đích:** Định nghĩa lịch/quy tắc công việc chăm sóc (một lần hoặc lặp lại) gắn với một thú cưng và phân công cho thành viên Household.

| Cột | Kiểu dữ liệu MySQL | Null | Default | Ràng buộc / Ghi chú |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | NOT NULL | AUTO_INCREMENT | **PK** |
| `household_id` | `BIGINT` | NOT NULL | — | **FK** → `households(id)` (`ON DELETE RESTRICT`) |
| `pet_id` | `BIGINT` | NOT NULL | — | **FK** → `pets(id)` (`ON DELETE RESTRICT`) |
| `title` | `VARCHAR(150)` | NOT NULL | — | Tên công việc (vd: *Cho ăn sáng*, *Uống thuốc theo đơn*) |
| `task_type` | `VARCHAR(30)` | NOT NULL | — | `FEEDING`, `MEDICATION`, `BATHING`, `HYGIENE`, `WALKING`, `VET_CHECKUP` |
| `instructions` | `TEXT` | NULL | NULL | Hướng dẫn chi tiết (khẩu phần, lưu ý) |
| `recurrence_type` | `VARCHAR(20)` | NOT NULL | `'ONCE'` | `ONCE`, `DAILY`, `WEEKLY`, `MONTHLY` |
| `recurrence_interval` | `INT` | NOT NULL | `1` | Bước lặp (`CHECK (recurrence_interval >= 1)`) |
| `days_of_week` | `VARCHAR(30)` | NULL | NULL | Dùng khi `WEEKLY`, vd: `MON,WED,FRI` |
| `start_date` | `DATE` | NOT NULL | — | Ngày bắt đầu hiệu lực |
| `end_date` | `DATE` | NULL | NULL | Ngày kết thúc (tùy chọn; `>= start_date`) |
| `scheduled_time` | `TIME` | NOT NULL | — | Giờ thực hiện trong ngày |
| `remind_before_minutes` | `INT` | NOT NULL | `30` | Số phút nhắc trước (`0`, `15`, `30`, `60`) |
| `assigned_to` | `BIGINT` | NULL | NULL | **FK** → `users(id)` (`ON DELETE SET NULL`), NULL = cả nhà cùng thấy |
| `status` | `VARCHAR(20)` | NOT NULL | `'ACTIVE'` | `ACTIVE`, `PAUSED`, `COMPLETED`, `CANCELLED` |
| `created_by` | `BIGINT` | NOT NULL | — | **FK** → `users(id)` (`ON DELETE RESTRICT`) |
| `created_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP` | Audit |
| `updated_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Audit |

- **Index:** `idx_ct_household_status (household_id, status)`, `idx_ct_pet_status (pet_id, status)`, `idx_ct_assigned_status (assigned_to, status)`.
- **Quy tắc xóa/cập nhật:** Không hard-delete nếu đã phát sinh `care_logs`; chuyển `status = 'CANCELLED'`. Khi sửa/hủy/tạm dừng, tự động hủy các Reminder `PENDING` tương ứng; không làm thay đổi các `care_logs` đã có.

---

### 2.9. Bảng `care_logs`
- **Mục đích:** Lưu lịch sử thực hiện độc lập cho từng mốc công việc chăm sóc. Bất biến với các thay đổi sau này của `care_tasks`.

| Cột | Kiểu dữ liệu MySQL | Null | Default | Ràng buộc / Ghi chú |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | NOT NULL | AUTO_INCREMENT | **PK** |
| `household_id` | `BIGINT` | NOT NULL | — | **FK** → `households(id)` (`ON DELETE RESTRICT`) |
| `care_task_id` | `BIGINT` | NOT NULL | — | **FK** → `care_tasks(id)` (`ON DELETE RESTRICT`) |
| `pet_id` | `BIGINT` | NOT NULL | — | **FK** → `pets(id)` (`ON DELETE RESTRICT`) |
| `occurrence_date` | `DATE` | NOT NULL | — | Ngày của mốc công việc (khóa chống hoàn thành trùng) |
| `scheduled_at` | `TIMESTAMP` | NOT NULL | — | Mốc ngày + giờ dự kiến ban đầu |
| `task_title_snapshot` | `VARCHAR(150)` | NOT NULL | — | Bản sao tiêu đề tại thời điểm ghi nhận |
| `task_type_snapshot` | `VARCHAR(30)` | NOT NULL | — | Bản sao loại công việc tại thời điểm ghi nhận |
| `status` | `VARCHAR(20)` | NOT NULL | — | `COMPLETED`, `MISSED`, `CANCELLED` |
| `performed_by` | `BIGINT` | NULL | NULL | **FK** → `users(id)` (`ON DELETE RESTRICT`), NULL nếu Scheduler tự đánh dấu `MISSED` |
| `performed_at` | `TIMESTAMP` | NULL | NULL | Thời điểm thực hiện thực tế |
| `notes` | `TEXT` | NULL | NULL | Ghi chú của người thực hiện |
| `created_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP` | Audit |
| `updated_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Audit |

- **Unique Constraint:** `uk_care_log_task_occurrence (care_task_id, occurrence_date)` — chặn tuyệt đối việc 2 thành viên tạo 2 `CareLog` cho cùng một mốc ngày của một lịch.
- **Index:** `idx_cl_household_performed (household_id, performed_at DESC)`, `idx_cl_pet_occurrence (pet_id, occurrence_date DESC)`.
- **Quy tắc xóa/cập nhật:** Không xóa `care_logs`; không tự động sửa khi `care_tasks` bị chỉnh sửa/hủy.

---

### 2.10. Bảng `reminders`
- **Mục đích:** Quản lý hàng đợi và lịch sử các mốc nhắc việc được sinh bởi Spring Scheduling từ `care_tasks`, `vaccinations` và `health_records` (tái khám), bảo đảm chống gửi trùng tuyệt đối.

| Cột | Kiểu dữ liệu MySQL | Null | Default | Ràng buộc / Ghi chú |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | NOT NULL | AUTO_INCREMENT | **PK** |
| `household_id` | `BIGINT` | NOT NULL | — | **FK** → `households(id)` (`ON DELETE RESTRICT`) |
| `recipient_user_id` | `BIGINT` | NOT NULL | — | **FK** → `users(id)` (`ON DELETE RESTRICT`) |
| `source_type` | `VARCHAR(30)` | NOT NULL | — | `CARE_TASK`, `VACCINATION`, `HEALTH_FOLLOW_UP` |
| `source_id` | `BIGINT` | NOT NULL | — | ID của `care_tasks` / `vaccinations` / `health_records` |
| `occurrence_date` | `DATE` | NOT NULL | — | Ngày mốc của sự kiện cần nhắc |
| `trigger_at` | `TIMESTAMP` | NOT NULL | — | Thời điểm cần phát thông báo |
| `dedup_key` | `VARCHAR(160)` | NOT NULL | — | **UNIQUE** (`uk_reminders_dedup_key`), vd: `CARE_TASK:42:2026-11-28:U7` hoặc `VACCINATION:15:2026-12-05:D-7:U7` |
| `status` | `VARCHAR(20)` | NOT NULL | `'PENDING'` | `PENDING`, `SENT`, `CANCELLED`, `SKIPPED` |
| `sent_at` | `TIMESTAMP` | NULL | NULL | Thời điểm phát hành notification |
| `created_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP` | Audit |
| `updated_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Audit |

- **Unique Constraint:** `uk_reminders_dedup_key (dedup_key)`.
- **Index:** `idx_rem_status_trigger (status, trigger_at)`, `idx_rem_source (source_type, source_id, status)`.
- **Quy tắc xóa/cập nhật:** Khi lịch nguồn bị hủy/đổi giờ hoặc Pet bị Archive, tất cả reminder `PENDING` của `(source_type, source_id)` chuyển sang `CANCELLED`.

---

### 2.11. Bảng `notifications`
- **Mục đích:** Lưu thông báo trong ứng dụng (In-App Notification) hiển thị ở biểu tượng chuông và trang Thông báo của từng User.

| Cột | Kiểu dữ liệu MySQL | Null | Default | Ràng buộc / Ghi chú |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | NOT NULL | AUTO_INCREMENT | **PK** |
| `user_id` | `BIGINT` | NOT NULL | — | **FK** → `users(id)` (`ON DELETE RESTRICT`) |
| `household_id` | `BIGINT` | NULL | NULL | **FK** → `households(id)` (`ON DELETE SET NULL`) |
| `reminder_id` | `BIGINT` | NULL | NULL | **FK** → `reminders(id)` (`ON DELETE SET NULL`) |
| `type` | `VARCHAR(40)` | NOT NULL | — | `CARE_REMINDER`, `VACCINATION_REMINDER`, `FOLLOW_UP_REMINDER`, `HOUSEHOLD_INVITATION`, `TASK_UNASSIGNED` |
| `title` | `VARCHAR(180)` | NOT NULL | — | Tiêu đề thông báo |
| `message` | `TEXT` | NOT NULL | — | Nội dung chi tiết |
| `target_url` | `VARCHAR(300)` | NULL | NULL | Đường dẫn nội bộ khi click vào thông báo |
| `dedup_key` | `VARCHAR(160)` | NULL | NULL | **UNIQUE** (`uk_notifications_dedup_key`), chống tạo trùng khi retry |
| `status` | `VARCHAR(20)` | NOT NULL | `'UNREAD'` | `UNREAD`, `READ`, `DISMISSED` |
| `read_at` | `TIMESTAMP` | NULL | NULL | Thời điểm người dùng đọc |
| `created_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP` | Audit |
| `updated_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Audit |

- **Index:** `idx_notif_user_status_created (user_id, status, created_at DESC)`, `idx_notif_reminder (reminder_id)`.
- **Quy tắc xóa/cập nhật:** Khi nguồn bị hủy sau khi thông báo đã sinh nhưng người dùng chưa đọc, có thể chuyển `status = 'DISMISSED'` nếu cần tránh gây nhầm lẫn.

---

### 2.12. Bảng `expenses`
- **Mục đích:** Ghi nhận và thống kê chi phí chăm sóc thú cưng theo Household, theo tháng, theo danh mục và theo từng Pet (hoặc chi phí chung).

| Cột | Kiểu dữ liệu MySQL | Null | Default | Ràng buộc / Ghi chú |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | NOT NULL | AUTO_INCREMENT | **PK** |
| `household_id` | `BIGINT` | NOT NULL | — | **FK** → `households(id)` (`ON DELETE RESTRICT`) |
| `pet_id` | `BIGINT` | NULL | NULL | **FK** → `pets(id)` (`ON DELETE RESTRICT`), NULL = chi phí chung cho thú cưng trong Household |
| `category` | `VARCHAR(30)` | NOT NULL | — | `FOOD`, `MEDICAL`, `VACCINATION`, `GROOMING`, `ACCESSORIES`, `OTHER` |
| `amount` | `DECIMAL(12,2)` | NOT NULL | — | `CHECK (amount > 0)` |
| `expense_date` | `DATE` | NOT NULL | — | Ngày phát sinh chi phí |
| `description` | `VARCHAR(300)` | NULL | NULL | Mô tả khoản chi |
| `recorded_by` | `BIGINT` | NOT NULL | — | **FK** → `users(id)` (`ON DELETE RESTRICT`) |
| `deleted_at` | `TIMESTAMP` | NULL | NULL | Soft delete để giữ tính kiểm toán khi cần |
| `created_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP` | Audit |
| `updated_at` | `TIMESTAMP` | NOT NULL | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Audit |

- **Index:** `idx_exp_household_date (household_id, expense_date DESC)`, `idx_exp_household_pet_date (household_id, pet_id, expense_date DESC)`, `idx_exp_household_category_date (household_id, category, expense_date)`.
- **Quy tắc xóa/cập nhật:** Xóa mềm bằng `deleted_at = NOW()`. Mọi truy vấn danh sách và tổng hợp chi phí lọc `deleted_at IS NULL`.

---

## 3. Giải thích các quan hệ & Toàn vẹn dữ liệu

1. **`users` ↔ `households` (N–N thông qua `household_members`):**
   - Một `User` có thể tham gia nhiều `Household`; một `Household` có nhiều `User`.
   - Quan hệ được gắn thêm thuộc tính `role` (`OWNER`/`MEMBER`) và `status` (`ACTIVE`/`LEFT`/`REMOVED`) để hỗ trợ phân quyền độc lập theo từng hộ.
2. **`households` → `pets` (1–N):**
   - Một `Household` quản lý nhiều `Pet`. Cột `pets.household_id` là `NOT NULL`, đảm bảo mỗi `Pet` luôn thuộc đúng 1 `Household` tại một thời điểm.
3. **`pets` → `health_records` và `vaccinations` (1–N):**
   - Một `Pet` có nhiều bản ghi sức khỏe và tiêm phòng. Cả 2 bảng lưu kèm `household_id` (đồng bộ với `pet.household_id` tại tầng Service) để tối ưu truy vấn Dashboard và kiểm tra quyền mà không cần join sâu nhiều lớp.
4. **`care_tasks` → `care_logs` (1–N):**
   - Một `CareTask` lặp lại (vd: cho ăn hằng ngày) sinh ra nhiều `CareLog` theo từng `occurrence_date`.
   - `care_logs` lưu thêm `task_title_snapshot` và `task_type_snapshot` để dù `care_tasks` bị sửa tên, đổi giờ hay hủy sau này, lịch sử chăm sóc cũ vẫn phản ánh đúng những gì đã làm.
5. **`reminders` → đối tượng lịch nguồn (Polymorphic Logical Reference):**
   - `reminders` liên kết logic qua `(source_type, source_id)` tới `care_tasks`, `vaccinations` hoặc `health_records` (có `follow_up_date`).
   - Do MySQL không hỗ trợ FK đa hình, tính toàn vẹn được đảm bảo ở tầng Service: mọi thao tác sửa/hủy lịch nguồn đều gọi `ReminderSyncService` trong cùng transaction để cập nhật/hủy reminder tương ứng.
6. **`expenses` → `households` (N–1 bắt buộc) và `pets` (N–1 tùy chọn):**
   - Chi phí luôn thuộc 1 `Household` (`NOT NULL`) và có thể gắn với 1 `Pet` cụ thể hoặc để `pet_id = NULL` (chi phí mua chung như bao hạt/cát vệ sinh cho nhiều bé). Khi `pet_id` khác NULL, Service bắt buộc kiểm chứng `pet.household_id == expense.household_id`.
7. **Chính sách xóa dữ liệu (Data Integrity Policy):**
   - **Không dùng `ON DELETE CASCADE` cho dữ liệu nghiệp vụ chính** (`households`, `pets`, `care_tasks`, `users`) để tránh xóa nhầm kéo theo mất toàn bộ lịch sử sức khỏe, chăm sóc và tài chính.
   - Sử dụng `ON DELETE RESTRICT` + cơ chế **Archive / Cancel / Soft Delete** ở tầng ứng dụng (`pets.status = 'ARCHIVED'`, `care_tasks.status = 'CANCELLED'`, `expenses.deleted_at`).

---

## 4. Tổng hợp Constraint và Index trọng yếu

### 4.1. Unique Constraints & Check Constraints
| Bảng | Tên Constraint | Cột / Biểu thức | Mục đích nghiệp vụ |
| :--- | :--- | :--- | :--- |
| `users` | `uk_users_email` | `(email)` | Email đăng nhập duy nhất toàn hệ thống |
| `household_members` | `uk_hm_household_user` | `(household_id, user_id)` | Một user không bị lặp dòng membership trong cùng household |
| `household_invitations` | `uk_inv_token` | `(token)` | Token lời mời duy nhất |
| `household_invitations` | `uk_inv_household_pending_email` | `(household_id, pending_email)` | Chống tạo trùng nhiều lời mời `PENDING` cùng lúc |
| `care_logs` | `uk_care_log_task_occurrence` | `(care_task_id, occurrence_date)` | Chống 2 thành viên hoàn thành trùng 1 mốc công việc |
| `reminders` | `uk_reminders_dedup_key` | `(dedup_key)` | Chống Scheduler tạo trùng nhắc việc |
| `notifications` | `uk_notifications_dedup_key` | `(dedup_key)` | Chống gửi trùng thông báo trong ứng dụng |
| `pets` | `chk_pets_weight` | `weight_kg IS NULL OR weight_kg > 0` | Cân nặng hợp lệ |
| `vaccinations` | `chk_vac_dates` | `next_due_date IS NULL OR next_due_date >= vaccinated_date` | Ngày tiêm nhắc không trước ngày tiêm |
| `care_tasks` | `chk_ct_interval` | `recurrence_interval >= 1` | Bước lặp dương |
| `expenses` | `chk_exp_amount` | `amount > 0` | Số tiền chi phí luôn dương |

### 4.2. Indexes phục vụ truy vấn chính
- **Auth & Membership:** `idx_hm_user_status (user_id, status)`, `idx_hm_household_role_status (household_id, role, status)`
- **Dashboard & Today Tasks:** `idx_pets_household_status (household_id, status)`, `idx_ct_household_status (household_id, status)`, `idx_cl_household_performed (household_id, performed_at DESC)`
- **Health Timeline & Alerts:** `idx_hr_pet_visit_date (pet_id, visit_date DESC)`, `idx_hr_household_followup (household_id, follow_up_date)`, `idx_vac_household_next_due (household_id, next_due_date)`
- **Scheduler & Notifications:** `idx_rem_status_trigger (status, trigger_at)`, `idx_rem_source (source_type, source_id, status)`, `idx_notif_user_status_created (user_id, status, created_at DESC)`
- **Monthly Expense Report:** `idx_exp_household_date (household_id, expense_date DESC)`, `idx_exp_household_category_date (household_id, category, expense_date)`

---

## 5. Package Structure (Modular Monolith)

Cấu trúc ưu tiên chia theo **module nghiệp vụ**, bên trong mỗi module chia lớp vừa đủ (`controller`, `service`, `repository`, `entity`, `dto`, `mapper` / `validation` chỉ tạo khi module thực sự có logic chuyển đổi hoặc validator riêng).

```text
src/main/java/com/pawcare/
├── PawCareApplication.java
├── config/
│   ├── SecurityConfig.java              # Session-based Auth, CSRF, RBAC routes
│   ├── JpaAuditingConfig.java           # @EnableJpaAuditing (createdAt, updatedAt)
│   ├── SchedulingConfig.java            # @EnableScheduling + TimeZone Asia/Ho_Chi_Minh
│   └── WebMvcConfig.java                # Static upload resource handler, interceptors
├── common/
│   ├── entity/
│   │   └── BaseAuditEntity.java         # @MappedSuperclass: createdAt, updatedAt
│   ├── exception/
│   │   ├── GlobalExceptionHandler.java  # Xử lý lỗi tập trung cho Thymeleaf view
│   │   ├── ResourceNotFoundException.java
│   │   ├── AccessDeniedHouseholdException.java
│   │   └── BusinessRuleException.java
│   ├── storage/
│   │   └── LocalFileStorageService.java # Lưu & validate ảnh đại diện (JPG/PNG/WebP)
│   └── util/
│       └── DateTimeUtils.java
├── security/
│   ├── CustomUserDetails.java           # Chứa userId, email, role, status
│   ├── CustomUserDetailsService.java
│   ├── ActiveHouseholdResolver.java     # Đọc/ghi activeHouseholdId trong HttpSession + xác thực DB
│   └── HouseholdAccessGuard.java        # Cổng kiểm tra quyền thành viên / OWNER bắt buộc
├── user/
│   ├── controller/ (AuthController, ProfileController, AdminUserController)
│   ├── service/    (AuthService, UserService, AdminUserService)
│   ├── repository/ (UserRepository)
│   ├── entity/     (User, SystemRole, UserStatus)
│   └── dto/        (RegisterForm, ProfileUpdateForm, ChangePasswordForm, UserViewDto)
├── household/
│   ├── controller/ (HouseholdController, InvitationController)
│   ├── service/    (HouseholdService, HouseholdMemberService, InvitationService)
│   ├── repository/ (HouseholdRepository, HouseholdMemberRepository, HouseholdInvitationRepository)
│   ├── entity/     (Household, HouseholdMember, HouseholdInvitation, HouseholdRole, MemberStatus, InvitationStatus)
│   └── dto/        (HouseholdForm, InviteMemberForm, HouseholdViewDto, MemberViewDto)
├── pet/
│   ├── controller/ (PetController)
│   ├── service/    (PetService)
│   ├── repository/ (PetRepository)
│   ├── entity/     (Pet, PetSpecies, PetGender, PetStatus)
│   └── dto/        (PetForm, PetDetailDto, PetSummaryDto)
├── health/
│   ├── controller/ (HealthController)
│   ├── service/    (HealthRecordService, VaccinationService, HealthTimelineService)
│   ├── repository/ (HealthRecordRepository, VaccinationRepository)
│   ├── entity/     (HealthRecord, Vaccination, HealthRecordType, HealthSourceType)
│   └── dto/        (HealthRecordForm, VaccinationForm, TimelineItemDto)
├── care/
│   ├── controller/ (CareTaskController, CareLogController)
│   ├── service/    (CareTaskService, CareLogService, RecurrenceCalculator)
│   ├── repository/ (CareTaskRepository, CareLogRepository)
│   ├── entity/     (CareTask, CareLog, CareTaskType, RecurrenceType, CareTaskStatus, CareLogStatus)
│   └── dto/        (CareTaskForm, CareLogActionForm, TodayTaskDto, CareLogViewDto)
├── reminder/
│   ├── service/    (ReminderScheduler, ReminderGenerationService, ReminderSyncService)
│   ├── repository/ (ReminderRepository)
│   └── entity/     (Reminder, ReminderSourceType, ReminderStatus)
├── notification/
│   ├── controller/ (NotificationController)
│   ├── service/    (NotificationService)
│   ├── repository/ (NotificationRepository)
│   ├── entity/     (Notification, NotificationType, NotificationStatus)
│   └── dto/        (NotificationDto)
├── expense/
│   ├── controller/ (ExpenseController)
│   ├── service/    (ExpenseService)
│   ├── repository/ (ExpenseRepository)
│   ├── entity/     (Expense, ExpenseCategory)
│   └── dto/        (ExpenseForm, ExpenseFilter, MonthlyExpenseSummaryDto)
└── dashboard/
    ├── controller/ (DashboardController)
    ├── service/    (DashboardService)
    └── dto/        (DashboardViewDto)
```

---

## 6. Kiến trúc Backend & Thiết kế các thành phần

### 6.1. Phân tách trách nhiệm các tầng
- **Controller (Thin Controller):** Nhận HTTP request, bind `Form/DTO` có `@Valid`, kiểm tra `BindingResult`, gọi `Service`, đưa dữ liệu vào `Model` và trả về tên Thymeleaf view hoặc `redirect:` (mẫu **PRG – Post/Redirect/Get** kèm `RedirectAttributes` flash message). Không chứa logic nghiệp vụ hay truy vấn Repository trực tiếp.
- **Service:** Nơi duy nhất chứa Business Rules, gọi `HouseholdAccessGuard`, điều phối nhiều Repository và kiểm soát Transaction.
- **Repository:** Kế thừa `JpaRepository`, chỉ chứa truy vấn dữ liệu (Derived Queries, `@Query` JPQL có lọc `householdId` và Projection/DTO cho thống kê).

### 6.2. Entity, DTO & Mapping
- **Entity:** Dùng `@ManyToOne(fetch = FetchType.LAZY)` cho mọi quan hệ nhiều-một để tránh lỗi N+1 và load thừa. Không expose Entity trực tiếp ra form binding của Thymeleaf.
- **DTO / Form Object:** Tách rõ `*Form` (input từ người dùng có annotation `@NotBlank`, `@Positive`, `@PastOrPresent`, `@Email`, `@Size`) và `*ViewDto` (dữ liệu hiển thị, thống kê).
- **Mapper:** Dùng phương thức tĩnh hoặc Mapper class đơn giản trong từng module (không cần thêm MapStruct nếu không cần thiết để giữ build nhẹ và dễ debug).

### 6.3. Transaction Boundaries (`@Transactional`)
- Đặt `@Transactional(readOnly = true)` ở mức class cho các Service đọc nhiều; đặt `@Transactional` ở mức method cho các thao tác ghi.
- Các thao tác đa bước bắt buộc gói trong **1 Transaction nguyên tử**:
  - `HouseholdService.createHousehold`: tạo `Household` + tạo `HouseholdMember(OWNER)`.
  - `InvitationService.acceptInvitation`: kiểm tra hạn + đổi `Invitation = ACCEPTED` + tạo/kích hoạt `HouseholdMember(ACTIVE)` + tạo `Notification` cho Owner.
  - `PetService.archivePet`: đổi `Pet = ARCHIVED` + tạm dừng/hủy các `CareTask` đang `ACTIVE` của Pet + gọi `ReminderSyncService` hủy các `Reminder` đang `PENDING`.
  - `CareLogService.recordCareLog`: kiểm tra quyền + lưu `CareLog` (chặn trùng qua `UK`) + cập nhật `CareTask = COMPLETED` (nếu `ONCE`) + đánh dấu `SKIPPED/CANCELLED` cho reminder chưa gửi của mốc đó.
  - `HouseholdMemberService.removeOrLeaveMember`: kiểm tra không phải `OWNER` cuối cùng (với khóa bi quan/kiểm đếm trong transaction) + cập nhật `status` + set `assignedTo = null` cho các `CareTask` đang giao + gửi thông báo cho `OWNER`.

### 6.4. Exception Handling & Validation
- `GlobalExceptionHandler` (`@ControllerAdvice`) bắt:
  - `AccessDeniedHouseholdException` / Spring `AccessDeniedException` → trả trang `errors/403`.
  - `ResourceNotFoundException` → trả trang `errors/404`.
  - `BusinessRuleException` → redirect kèm flash error message hoặc hiển thị thông báo rõ ràng trên form.
  - `DataIntegrityViolationException` (vd: double-complete `CareLog` hoặc trùng `PENDING` invitation do race condition) → dịch sang thông báo nghiệp vụ dễ hiểu.
- Validation phía server dùng Jakarta Validation + custom validator khi cần (vd: `endDate >= startDate`, `nextDueDate >= vaccinatedDate`, định dạng file upload).

### 6.5. Pagination & Sorting
- Dùng `Pageable` / `Page<T>` của Spring Data cho các danh sách có thể phình to theo thời gian: `CareLog`, `Expense`, `Notification`, `AdminUserList` (mặc định 10–20 dòng/trang, sort giảm dần theo thời gian).

---

## 7. Luồng xử lý nghiệp vụ quan trọng

### 7.1. Luồng Bảo vệ Owner cuối cùng
1. Nhận yêu cầu rời Household / xóa thành viên / hạ quyền `OWNER` → `MEMBER`.
2. `HouseholdAccessGuard` xác nhận người thực hiện có quyền hợp lệ.
3. Trong `@Transactional`, đếm số `HouseholdMember` có `householdId = X`, `role = OWNER`, `status = ACTIVE`.
4. Nếu mục tiêu là `OWNER` và tổng số `OWNER` đang hoạt động `<= 1` → ném `BusinessRuleException("Cần chỉ định ít nhất một Owner khác trước khi rời hoặc hạ quyền.")`.
5. Nếu hợp lệ → cập nhật trạng thái thành viên, gỡ `assignedTo = null` trên các `CareTask` liên quan.

### 7.2. Luồng Reminder Scheduler (Chống trùng & Đồng bộ lịch nguồn)
1. `ReminderScheduler` chạy định kỳ mỗi 5 phút (`@Scheduled(cron = "0 */5 * * * *", zone = "Asia/Ho_Chi_Minh")`).
2. **Bước A (Chăm sóc):** Quét các `CareTask` (`status = ACTIVE`, `pet.status = ACTIVE`) có mốc hôm nay khớp `RecurrenceCalculator` và thời điểm hiện tại nằm trong cửa sổ `[scheduledTime - remindBeforeMinutes, scheduledTime]`.
   - Kiểm tra `care_logs` đã tồn tại bản ghi cho `(careTaskId, today)` chưa; nếu đã có → bỏ qua.
   - Xác định danh sách người nhận: `assignedTo` (nếu có và còn `ACTIVE`) hoặc toàn bộ thành viên `ACTIVE` của Household.
   - Tạo `dedup_key = "CARE_TASK:" + taskId + ":" + today + ":U" + userId`. Nếu chưa tồn tại trong `reminders` → tạo `Reminder(SENT)` + `Notification(UNREAD)`.
3. **Bước B (Tiêm phòng & Tái khám):** Quét `vaccinations.next_due_date` (còn 7 ngày và đúng ngày `D-0`) và `health_records.follow_up_date` (còn 3 ngày và đúng ngày `D-0`) của các Pet đang `ACTIVE`. Sinh `dedup_key` theo mốc (`D-7`, `D-3`, `D-0`) để chỉ nhắc đúng 1 lần mỗi mốc.
4. **Bước C (Đồng bộ khi sửa/hủy):** Khi `CareTask`, `Vaccination`, `HealthRecord` thay đổi thời gian/bị hủy hoặc `Pet` bị Archive, `ReminderSyncService` chuyển các `Reminder` đang `PENDING` sang `CANCELLED` và đánh dấu `DISMISSED` các thông báo nhắc việc chưa đọc của mốc cũ nếu không còn hiệu lực.

---

## 8. Security Design

1. **Authentication (Session-based):**
   - Spring Security Form Login (`/login`), Logout (`/logout` qua POST có CSRF token), mã hóa mật khẩu `BCryptPasswordEncoder`.
   - Tài khoản có `status = LOCKED` bị chặn đăng nhập ngay tại `CustomUserDetails.isAccountNonLocked()`.
   - Cấu hình `sessionFixation().migrateSession()` và `HttpOnly`, `SameSite=Lax` cho session cookie (`Secure=true` trên production HTTPS).
2. **Authorization 2 lớp (Tách biệt tuyệt đối):**
   - **Lớp 1 – URL / System Role (`SecurityFilterChain`):**
     - Public: `/`, `/login`, `/register`, `/css/**`, `/js/**`, `/images/**`, `/error`.
     - Admin only: `/admin/**` yêu cầu `hasRole("ADMIN")`.
     - Authenticated: mọi route nghiệp vụ (`/dashboard/**`, `/households/**`, `/pets/**`, `/health/**`, `/care/**`, `/expenses/**`, `/notifications/**`, `/profile/**`) yêu cầu `authenticated()`.
   - **Lớp 2 – Resource-level Authorization (`HouseholdAccessGuard`):**
     - Mọi Service method thao tác với tài nguyên Household đều bắt buộc gọi:
       - `requireMember(userId, householdId)` → xác nhận tồn tại `HouseholdMember(ACTIVE)`.
       - `requireOwner(userId, householdId)` → xác nhận `role == OWNER` và `status == ACTIVE`.
       - `requireResourceInHousehold(resourceHouseholdId, activeHouseholdId)` → chống IDOR khi người dùng đổi `petId`, `taskId`, `expenseId` trên URL.
     - `ADMIN` không vượt qua lớp kiểm tra này nếu không là thành viên của Household đó.
3. **Bảo vệ Upload File:**
   - Chỉ chấp nhận MIME/extension `image/jpeg`, `image/png`, `image/webp`; giới hạn dung lượng (vd: tối đa 2MB); đổi tên file bằng UUID ngẫu nhiên (chống Path Traversal và ghi đè file).

---

## 9. Cấu hình môi trường & Bảo mật Database

### 9.1. Tách biệt cấu hình Local và Production
- `src/main/resources/application.yml` (commit lên Git, **không chứa secret**):
  ```yaml
  spring:
    application:
      name: pawcare
    datasource:
      url: ${DB_URL}
      username: ${DB_USERNAME}
      password: ${DB_PASSWORD}
    jpa:
      open-in-view: false
      hibernate:
        ddl-auto: ${JPA_DDL_AUTO:validate}
      properties:
        hibernate:
          jdbc:
            time_zone: Asia/Ho_Chi_Minh
  pawcare:
    storage:
      upload-dir: ${UPLOAD_DIR:uploads}
  ```
- `application-local.yml` (nằm trong `.gitignore`, **không commit**): chỉ dùng khi cần override cục bộ (như bật SQL logging), vẫn nên ưu tiên đọc biến môi trường từ `.env` hoặc cấu hình Run Configuration của IDE.
- `.env.example` (commit lên Git, chỉ chứa placeholder):
  ```env
  DB_URL=jdbc:mysql://localhost:3306/pawcare_db?useSSL=false&serverTimezone=Asia/Ho_Chi_Minh&allowPublicKeyRetrieval=true
  DB_USERNAME=your_db_username
  DB_PASSWORD=your_db_password
  JPA_DDL_AUTO=validate
  SPRING_PROFILES_ACTIVE=local
  UPLOAD_DIR=uploads
  ```
- **Trên Render (Production):** Khai báo `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `SPRING_PROFILES_ACTIVE=prod`, `JPA_DDL_AUTO=validate` trực tiếp tại **Render Dashboard → Environment Variables**. Không bao giờ đưa mật khẩu thật vào file cấu hình, script SQL hay README.
- **Bảo vệ `.gitignore`:** Bắt buộc chặn `.env`, `.env.*`, `!.env.example`, `local.env`, `*.env`, `application-local.*`, `*.log`, `uploads/`, `target/`, `.idea/`, `.vscode/`.

---

## 10. Kế hoạch tạo Database và triển khai từng module

### Bước 1: Khởi tạo Schema Database (SQL Migration)
- Đề xuất dùng **Flyway** (`src/main/resources/db/migration/V1__init_schema.sql`) ngay từ Phase 3 để quản lý phiên bản schema MySQL rõ ràng, kết hợp `spring.jpa.hibernate.ddl-auto=validate` giúp Hibernate tự kiểm tra Entity khớp 100% với bảng MySQL (tránh rủi ro `ddl-auto=update` âm thầm làm sai lệch constraint/index).

### Bước 2: Thứ tự triển khai các module Backend
1. **Bootstrap & Infrastructure:** `pom.xml`, `.gitignore`, `.env.example`, `application.yml`, `V1__init_schema.sql`, `BaseAuditEntity`, `GlobalExceptionHandler`, `SecurityConfig`.
2. **Module `user` & `security`:** Đăng ký, đăng nhập/đăng xuất, hồ sơ cá nhân, đổi mật khẩu, Admin khóa/mở khóa tài khoản.
3. **Module `household`:** Tạo Household, `ActiveHouseholdResolver`, `HouseholdAccessGuard`, mời thành viên, phản hồi lời mời, quản lý thành viên & bảo vệ Owner cuối cùng (+ Unit Test).
4. **Module `pet` & `health`:** CRUD + Archive/Restore Pet, upload ảnh, HealthRecord, Vaccination, Health Timeline (+ Unit Test).
5. **Module `care`, `reminder` & `notification`:** CareTask (một lần & lặp lại), `RecurrenceCalculator`, CareLog bất biến & chống trùng, `ReminderScheduler`, `ReminderSyncService`, In-App Notification (+ Unit Test).
6. **Module `expense` & `dashboard`:** CRUD Expense (soft delete), thống kê theo tháng/danh mục/thú cưng, Dashboard tổng hợp Active Household (+ Unit Test).
7. **UI Polish, Validation & Hardening:** Hoàn thiện giao diện Thymeleaf bằng `@ui-ux-pro-max`, rà soát `@lint-and-validate`, kiểm tra toàn bộ kiểm thử và cấu hình sẵn sàng triển khai.
