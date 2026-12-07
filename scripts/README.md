# PawCare Database Backup & Import Scripts

Bộ script này tách biệt hoàn toàn **Schema & System Data Migration (Flyway `V1`–`V30`)**, **Incremental Demo Seed Data (`scripts/seed/` + `run-demo-enrichment.ps1`)** và **Data Backup/Import (`export-local-db.ps1` + `import-data.ps1`)**, bảo vệ tuyệt đối ID gốc, khóa ngoại và bộ đếm `AUTO_INCREMENT`.

> **Quan trọng:** Không lưu mật khẩu hay dữ liệu thật trong thư mục `scripts/`. Dữ liệu sao lưu nằm trong `local-db/pawcare-db/` (đã bị loại trừ khỏi Git qua `.gitignore`). Quy định cập nhật Seed Data liên tục từ Prompt 12 trở đi xem tại [AGENTS.md](../AGENTS.md) và [scripts/seed/README.md](seed/README.md).

---

## 1. Sao lưu dữ liệu Local (`export-local-db.ps1`)

Chạy trên máy Local mỗi khi muốn cập nhật bản sao lưu từ database cấu hình trong `.env`:

```powershell
.\scripts\export-local-db.ps1
```

Kết quả được tạo tại `local-db/pawcare-db/`:
- `schema/schema-snapshot.sql`: Bản chụp cấu trúc tham khảo (Flyway vẫn là nguồn quản lý schema chính thức).
- `data/01_users.sql` ... `data/39_admin_audit_logs.sql`: Dữ liệu tách theo từng bảng (đủ 39 bảng nghiệp vụ), sắp xếp đúng thứ tự phụ thuộc khóa ngoại, giữ nguyên ID và ký tự tiếng Việt `utf8mb4`.
- `data/99_sync_auto_increment.sql`: Câu lệnh đồng bộ `AUTO_INCREMENT` theo bộ đếm thực tế của Local.
- `manifest.json`: Thống kê phiên bản Flyway, phân loại dữ liệu (`SYSTEM` / `HYBRID_SYSTEM_AND_DEMO` / `DEMO_AND_USER`), số lượng bản ghi, `MIN(id)`, `MAX(id)`, và `AUTO_INCREMENT` của từng bảng.
- `local-db/backups/pawcare-db-<YYYYMMDD-HHmmss>/`: Bản sao lưu timestamp tự động của lần xuất trước đó (tránh ghi đè âm thầm).

---

## 2. Import dữ liệu lên Render (`import-data.ps1`)

> **Điều kiện tiên quyết:** Ứng dụng PawCare trên Render đã khởi động ít nhất 1 lần để **Flyway tự động chạy đủ migration `V1`–`V30`**. Không chạy `import-data.ps1` tự động lên Production nếu chưa đối chiếu xung đột với dữ liệu hiện có trên Render.

### Bước 1: Thiết lập biến môi trường tạm thời trên PowerShell (không ghi vào file code)
```powershell
$env:TARGET_DB_HOST     = "<mysql-host-cua-render>"
$env:TARGET_DB_PORT     = "3306"
$env:TARGET_DB_NAME     = "<ten-database-dich>"
$env:TARGET_DB_USERNAME = "<user-dich>"
$env:TARGET_DB_PASSWORD = "<mat-khau-dich>"
# Tuy chon neu nha cung cap MySQL yeu cau SSL:
# $env:TARGET_DB_SSL_MODE = "REQUIRED"
```

### Bước 2: Chạy kiểm tra trước (`-DryRun`) – không ghi dữ liệu
```powershell
.\scripts\import-data.ps1 -DryRun
```
Script sẽ kiểm tra kết nối, sự tồn tại của bảng, số lượng dòng sẽ thêm mới, số dòng đã trùng khớp (sẽ bỏ qua), và **báo lỗi ngay nếu phát hiện cùng ID nhưng khác dữ liệu**.

### Bước 3: Chạy import chính thức
```powershell
.\scripts\import-data.ps1
```

### Bước 4: Xóa biến môi trường nhạy cảm khỏi phiên PowerShell
```powershell
Remove-Item Env:TARGET_DB_HOST, Env:TARGET_DB_PORT, Env:TARGET_DB_NAME, Env:TARGET_DB_USERNAME, Env:TARGET_DB_PASSWORD, Env:TARGET_DB_SSL_MODE -ErrorAction SilentlyContinue
```

---

## 3. Cơ chế an toàn tích hợp trong `import-data.ps1`
1. **Chống import trùng (Idempotent):** So sánh toàn bộ cột bằng toán tử NULL-safe `<=>` của MySQL thông qua `TEMPORARY TABLE`; bản ghi đã có và khớp 100% sẽ tự động bỏ qua.
2. **Phát hiện xung đột:** Nếu ID đã tồn tại trên DB đích nhưng có ít nhất 1 cột khác nội dung → `SIGNAL SQLSTATE '45000'`, dừng ngay lập tức, **tuyệt đối không ghi đè hay xóa dữ liệu đích**.
3. **Transaction:** Toàn bộ lệnh `INSERT` chạy trong `START TRANSACTION ... COMMIT`, lỗi ở bất kỳ bảng nào sẽ rollback toàn bộ.
4. **Đồng bộ `AUTO_INCREMENT`:** Sau khi commit, tự động chạy `ALTER TABLE ... AUTO_INCREMENT = GREATEST(MAX(id) + 1, local_auto_increment)` cho mọi bảng để bản ghi mới sau này không bị trùng ID và không tái sử dụng ID đã xóa.
