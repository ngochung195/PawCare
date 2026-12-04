# PawCare – AI Agent Development & Continuous Seed Data Rules

> Tài liệu quy chuẩn bắt buộc dành cho mọi AI Coding Agent làm việc trên Repository **PawCare**, áp dụng từ **Prompt 12 trở đi**.

---

## 1. Kiến trúc & Cơ chế Seed Data chính thức

- **Stack thực tế:** Java 17, Spring Boot 3.4.3, Spring Security 6, Thymeleaf, **MySQL 8.0** (Local & Render/Aiven Production), Flyway (`src/main/resources/db/migration/`), Maven, JUnit 5, H2 (test profile).
- **Cơ chế Seed Data chính thức (xác lập từ Prompt 11.1):**
  - **Incremental Idempotent Seed SQL (chỉ lưu Local, đã nằm trong `.gitignore` – KHÔNG đẩy lên Git):** `scripts/seed/demo-enrichment-v<prompt>.sql` (`v11`, `v12`, `v13`...).
  - **Runner chính thức:** `scripts/run-demo-enrichment.ps1` (tự động chạy toàn bộ `scripts/seed/demo-enrichment-*.sql` theo thứ tự tăng dần; đọc `.env` Local hoặc `TARGET_DB_*` khi dùng `-UseTargetEnv`).
  - **Tài liệu & Sổ theo dõi phiên bản Seed:** `scripts/seed/README.md`.
  - **Sao lưu / Import toàn bộ Local DB (không commit dữ liệu thật):** `scripts/export-local-db.ps1` + `scripts/import-data.ps1` (`local-db/pawcare-db/` đã nằm trong `.gitignore`).
  - **Tuyệt đối không** tạo file SQL/JSON/CSV rời rạc ngoài cơ chế `scripts/seed/` và `scripts/run-demo-enrichment.ps1`.

---

## 2. Quy trình bắt buộc cho mọi Prompt từ Prompt 12 trở đi

Mỗi Prompt triển khai bảng Database, Entity, quan hệ hoặc chức năng nghiệp vụ mới **bắt buộc** thực hiện đủ 6 bước sau:

### Bước 1 – Kiểm tra dữ liệu và Database hiện tại
Trước khi viết code:
- Đọc Schema hiện tại, Flyway Migration đã áp dụng (`V1`..`V<latest>`), Entity và các quan hệ.
- Đọc các file Seed hiện có trong `scripts/seed/` và kiểm tra dữ liệu Local hiện có.
- Xác định bản ghi cũ có thể tái sử dụng (`users`, `organizations`, `organization_members`, `customers`, `pets`...) và các bảng/dữ liệu mới cần bổ sung.
- Không giả định tên bảng/cột khi chưa kiểm tra Repository.

### Bước 2 – Triển khai Database và chức năng
- Tạo Flyway Migration mới tiếp theo phiên bản hiện tại (tuyệt đối không sửa Migration đã áp dụng).
- Đảm bảo khóa ngoại, `UNIQUE` constraint, index đầy đủ; viết SQL chuẩn, tương thích MySQL 8 (Production hiện tại) và tránh cú pháp đặc thù khó chuyển đổi sang PostgreSQL.
- Không tạo bảng hoặc cột trùng với cấu trúc đã có.

### Bước 3 – Bổ sung Seed Data (bắt buộc, không được bỏ qua)
Bổ sung dữ liệu kiểm thử cho:
1. Tất cả bảng mới được tạo.
2. Các bảng cũ cần thiết để liên kết với bảng mới.
3. Các quan hệ giữa dữ liệu cũ và mới.
4. Các trạng thái nghiệp vụ quan trọng.
5. Trường hợp dữ liệu thành công, thất bại/không hợp lệ, và trường hợp biên cần kiểm thử.
- **Tái sử dụng** dữ liệu cũ nếu đã tồn tại và phù hợp — không tạo trùng.

### Bước 4 – Cập nhật Seed Data chính thức
- Bổ sung file `scripts/seed/demo-enrichment-v<prompt>.sql` (hoặc cập nhật có kiểm soát theo quy ước trong `scripts/seed/README.md`).
- Cập nhật `scripts/export-local-db.ps1` nếu Prompt tạo thêm bảng mới (đúng thứ tự phụ thuộc khóa ngoại).
- Cập nhật sổ theo dõi phiên bản Seed trong `scripts/seed/README.md` (ghi rõ dữ liệu bổ sung cho Prompt hiện tại).
- Đảm bảo Seed cũ vẫn chạy bình thường và dữ liệu giữa các Prompt kế thừa liên tục.

### Bước 5 – Kế thừa dữ liệu liên tục giữa các Prompt
- Prompt sau kế thừa trực tiếp `User`, `Organization` (`PS-PETSPA`, `HH-*`), `Customer`, `Pet` và các bản ghi từ các Prompt trước.
- **Không** tạo lại toàn bộ dữ liệu cũ ở mỗi Prompt; chỉ bổ sung dữ liệu mới và liên kết còn thiếu.

### Bước 6 – Kiểm thử Seed Data
- Kiểm tra số lượng bản ghi mới, khóa ngoại, quan hệ giữa các bảng, trạng thái nghiệp vụ.
- Kiểm tra chạy Seed **nhiều lần liên tiếp (Idempotency)** không tạo dữ liệu trùng và không ghi đè dữ liệu người dùng đã chỉnh sửa.
- Kiểm tra chức năng và hiển thị giao diện với dữ liệu mới; khởi động lại ứng dụng và xác nhận dữ liệu vẫn tồn tại.
- Nếu phát sinh lỗi, bắt buộc dùng `@systematic-debugging` tìm nguyên nhân gốc rễ trước khi sửa.

---

## 3. Quy tắc quản lý dữ liệu

Phân biệt rõ 4 loại dữ liệu: **Existing Data** (dữ liệu đã có), **Demo Data** (trình diễn), **Test Data** (kiểm thử), **Production Data** (trên Render).

**Nghiêm cấm:**
- Xóa (`DROP`, `TRUNCATE`, `DELETE`) dữ liệu cũ để tạo dữ liệu mới.
- Tạo tài khoản trùng `email`, tạo `Organization` hoặc `Pet` hoặc `Customer` trùng.
- Ghi đè dữ liệu người dùng đã chỉnh sửa.
- Hard-code ID tự tăng của Local để dùng trên Render — **luôn tra cứu theo khóa nghiệp vụ ổn định** (`email`, `code`, `(organization_id, phone)`...).
- Tự động chạy Seed Data trên Production hoặc tự động đồng bộ toàn bộ Local DB lên Render.

---

## 4. Quy tắc riêng cho Render / Production

- Trong quá trình phát triển Local: viết Migration và Seed chuẩn SQL, không phụ thuộc ID Local, không giả định ID Local trùng ID Render, **không tự ý ghi hoặc đồng bộ lên Render**.
- Khi cần đồng bộ dữ liệu lên Render/Production, bắt buộc đủ 6 bước:
  1. Kiểm tra dữ liệu hiện có trên Render.
  2. So sánh với Seed Data mới.
  3. Xác định chính xác bản ghi cần bổ sung.
  4. Backup Database Production trước khi thay đổi.
  5. Trình bày kế hoạch đồng bộ chi tiết.
  6. Chờ người dùng xác nhận trước khi thực hiện.

---

## 5. Báo cáo bắt buộc sau mỗi Prompt từ Prompt 12 trở đi

Ngoài báo cáo chức năng (8 mục chuẩn PawCare), **mọi Prompt từ Prompt 12 trở đi bắt buộc phải có mục `SEED DATA UPDATE REPORT`**:

| Nội dung | Kết quả |
|---|---|
| Bảng mới được tạo | Danh sách bảng |
| Bảng cũ được tái sử dụng | Danh sách bảng |
| Bản ghi mới được thêm | Số lượng theo bảng |
| Bản ghi cũ được sử dụng | Danh sách |
| Quan hệ được thiết lập | Danh sách quan hệ |
| Trạng thái nghiệp vụ được tạo | Danh sách |
| File Seed được cập nhật | Đường dẫn |
| Manifest được cập nhật | Có / Không / Không áp dụng |
| Seed Idempotency | Đạt / Không đạt |
| Kiểm thử dữ liệu | Đạt / Không đạt |

- Nếu Prompt không tạo bảng mới và không cần bổ sung Seed Data, phải ghi rõ lý do trong bảng (không được bỏ qua mục này).
- Không được báo cáo Seed Data đã hoàn thành nếu chỉ `INSERT` trực tiếp trong DB mà chưa cập nhật vào cơ chế Seed chính thức (`scripts/seed/`).

---

## 6. Skills, Git và Bảo mật

- Tuân thủ các Skills trong `C:\Users\MHC\.agents\skills`:
  - `@brainstorming` trước khi phát triển tính năng mới.
  - `@concise-planning` lập kế hoạch và chờ xác nhận trước khi code.
  - `@ui-ux-pro-max` khi thiết kế hoặc chỉnh sửa giao diện.
  - `@lint-and-validate` sau mỗi bước code (`mvn clean test`).
  - `@systematic-debugging` khi phát sinh lỗi.
  - `@git-pushing` sau khi người dùng xác nhận tính năng ổn định (nhắc đẩy code, không tự commit/push).
- **Bảo mật:** `.env`, `local.env`, `local-db/` và `scripts/seed/*.sql` luôn nằm trong `.gitignore`; tuyệt đối không commit mật khẩu DB, API Key, dữ liệu seed Local hay Production Secrets; không dùng `git add -f` cho file seed `.sql`; biến môi trường thật cấu hình trực tiếp trên Render Environment Variables.
