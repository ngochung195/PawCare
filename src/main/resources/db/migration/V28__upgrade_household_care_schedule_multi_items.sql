-- ============================================================================
-- Prompt 22.2.2: Upgrade Household Care Schedule (Multi-Items, Duration, Scope)
-- Safe additive migration + non-destructive backfill for existing care_tasks
-- ============================================================================

-- 1. Phân biệt phạm vi Catalog (PET_SHOP / HOUSEHOLD / BOTH)
ALTER TABLE care_task_catalog
    ADD COLUMN audience_scope VARCHAR(20) NOT NULL DEFAULT 'PET_SHOP',
    ADD CONSTRAINT chk_catalog_audience_scope CHECK (audience_scope IN ('PET_SHOP', 'HOUSEHOLD', 'BOTH'));

CREATE INDEX idx_catalog_audience_status
    ON care_task_catalog (audience_scope, status);

-- Chỉ phân loại 6 System Catalog dùng chung (organization_id IS NULL);
-- giữ nguyên SYS-GROOM và toàn bộ bản ghi của Pet Shop ở PET_SHOP.
UPDATE care_task_catalog
SET audience_scope = 'BOTH'
WHERE organization_id IS NULL
  AND code IN ('SYS-BATH', 'SYS-DRY', 'SYS-EAR', 'SYS-NAIL', 'SYS-BRUSH', 'SYS-DENTAL');

-- 2. Bổ sung 4 công việc chuẩn dành riêng cho Household (organization_id IS NULL, idempotent)
INSERT INTO care_task_catalog (organization_id, parent_catalog_id, code, name, description, default_duration_minutes, base_price, status, audience_scope)
SELECT NULL, NULL, 'HH-FEED', 'Cho ăn', 'Chuẩn bị khẩu phần ăn phù hợp độ tuổi, cân nặng và kiểm tra nước uống sạch.', 15, 0.00, 'ACTIVE', 'HOUSEHOLD'
WHERE NOT EXISTS (SELECT 1 FROM care_task_catalog WHERE organization_id IS NULL AND code = 'HH-FEED');

INSERT INTO care_task_catalog (organization_id, parent_catalog_id, code, name, description, default_duration_minutes, base_price, status, audience_scope)
SELECT NULL, NULL, 'HH-WALK', 'Đi dạo', 'Dắt thú cưng đi dạo vận động ngoài trời an toàn với dây dắt phù hợp.', 30, 0.00, 'ACTIVE', 'HOUSEHOLD'
WHERE NOT EXISTS (SELECT 1 FROM care_task_catalog WHERE organization_id IS NULL AND code = 'HH-WALK');

INSERT INTO care_task_catalog (organization_id, parent_catalog_id, code, name, description, default_duration_minutes, base_price, status, audience_scope)
SELECT NULL, NULL, 'HH-CLEAN', 'Vệ sinh chuồng/khay cát', 'Dọn sạch chất thải, khử mùi và thay lót/cát vệ sinh cho khu vực ở của thú cưng.', 20, 0.00, 'ACTIVE', 'HOUSEHOLD'
WHERE NOT EXISTS (SELECT 1 FROM care_task_catalog WHERE organization_id IS NULL AND code = 'HH-CLEAN');

INSERT INTO care_task_catalog (organization_id, parent_catalog_id, code, name, description, default_duration_minutes, base_price, status, audience_scope)
SELECT NULL, NULL, 'HH-MED', 'Nhắc uống thuốc', 'Cho thú cưng uống thuốc hoặc bổ sung vitamin đúng liều theo chỉ định thú y.', 10, 0.00, 'ACTIVE', 'HOUSEHOLD'
WHERE NOT EXISTS (SELECT 1 FROM care_task_catalog WHERE organization_id IS NULL AND code = 'HH-MED');

-- Bổ sung bước mặc định trong care_task_step_templates cho 4 công việc Household (idempotent)
INSERT INTO care_task_step_templates (catalog_id, step_order, title, instructions, estimated_minutes, require_photo)
SELECT c.id, 1, 'Rửa sạch bát ăn và bát nước', 'Tráng sạch thức ăn thừa và thay nước uống mới.', 5, FALSE
FROM care_task_catalog c
WHERE c.organization_id IS NULL AND c.code = 'HH-FEED'
  AND NOT EXISTS (SELECT 1 FROM care_task_step_templates s WHERE s.catalog_id = c.id AND s.step_order = 1);

INSERT INTO care_task_step_templates (catalog_id, step_order, title, instructions, estimated_minutes, require_photo)
SELECT c.id, 2, 'Đong khẩu phần và cho ăn', 'Đong đúng lượng thức ăn theo khuyến nghị và quan sát phản ứng ăn uống.', 10, FALSE
FROM care_task_catalog c
WHERE c.organization_id IS NULL AND c.code = 'HH-FEED'
  AND NOT EXISTS (SELECT 1 FROM care_task_step_templates s WHERE s.catalog_id = c.id AND s.step_order = 2);

INSERT INTO care_task_step_templates (catalog_id, step_order, title, instructions, estimated_minutes, require_photo)
SELECT c.id, 1, 'Chuẩn bị dây dắt và túi dọn vệ sinh', 'Kiểm tra khóa vòng cổ/yếm chắc chắn trước khi ra ngoài.', 5, FALSE
FROM care_task_catalog c
WHERE c.organization_id IS NULL AND c.code = 'HH-WALK'
  AND NOT EXISTS (SELECT 1 FROM care_task_step_templates s WHERE s.catalog_id = c.id AND s.step_order = 1);

INSERT INTO care_task_step_templates (catalog_id, step_order, title, instructions, estimated_minutes, require_photo)
SELECT c.id, 2, 'Đi dạo vận động', 'Dắt thú cưng đi dạo theo lộ trình an toàn, chú ý nhiệt độ mặt đường.', 20, FALSE
FROM care_task_catalog c
WHERE c.organization_id IS NULL AND c.code = 'HH-WALK'
  AND NOT EXISTS (SELECT 1 FROM care_task_step_templates s WHERE s.catalog_id = c.id AND s.step_order = 2);

INSERT INTO care_task_step_templates (catalog_id, step_order, title, instructions, estimated_minutes, require_photo)
SELECT c.id, 3, 'Lau chân và cho uống nước khi về', 'Lau sạch bàn chân, kiểm tra ve rận và bổ sung nước mát.', 5, FALSE
FROM care_task_catalog c
WHERE c.organization_id IS NULL AND c.code = 'HH-WALK'
  AND NOT EXISTS (SELECT 1 FROM care_task_step_templates s WHERE s.catalog_id = c.id AND s.step_order = 3);

INSERT INTO care_task_step_templates (catalog_id, step_order, title, instructions, estimated_minutes, require_photo)
SELECT c.id, 1, 'Dọn bỏ chất thải và lót cũ', 'Thu gom sạch chất thải và rác trong chuồng/khay cát.', 10, FALSE
FROM care_task_catalog c
WHERE c.organization_id IS NULL AND c.code = 'HH-CLEAN'
  AND NOT EXISTS (SELECT 1 FROM care_task_step_templates s WHERE s.catalog_id = c.id AND s.step_order = 1);

INSERT INTO care_task_step_templates (catalog_id, step_order, title, instructions, estimated_minutes, require_photo)
SELECT c.id, 2, 'Khử khuẩn và bổ sung lót/cát mới', 'Lau khô bằng dung dịch an toàn cho thú cưng và thay lót/cát sạch.', 10, FALSE
FROM care_task_catalog c
WHERE c.organization_id IS NULL AND c.code = 'HH-CLEAN'
  AND NOT EXISTS (SELECT 1 FROM care_task_step_templates s WHERE s.catalog_id = c.id AND s.step_order = 2);

INSERT INTO care_task_step_templates (catalog_id, step_order, title, instructions, estimated_minutes, require_photo)
SELECT c.id, 1, 'Kiểm tra tên thuốc và liều lượng', 'Đối chiếu đúng đơn thuốc hoặc hướng dẫn của bác sĩ thú y.', 5, FALSE
FROM care_task_catalog c
WHERE c.organization_id IS NULL AND c.code = 'HH-MED'
  AND NOT EXISTS (SELECT 1 FROM care_task_step_templates s WHERE s.catalog_id = c.id AND s.step_order = 1);

INSERT INTO care_task_step_templates (catalog_id, step_order, title, instructions, estimated_minutes, require_photo)
SELECT c.id, 2, 'Cho uống thuốc và theo dõi', 'Cho uống đúng liều (có thể kèm thức ăn theo chỉ định) và quan sát sau uống.', 5, FALSE
FROM care_task_catalog c
WHERE c.organization_id IS NULL AND c.code = 'HH-MED'
  AND NOT EXISTS (SELECT 1 FROM care_task_step_templates s WHERE s.catalog_id = c.id AND s.step_order = 2);

-- 3. Mở rộng care_tasks (giữ nguyên toàn bộ cột cũ để bảo toàn tương thích)
ALTER TABLE care_tasks
    ADD COLUMN duration_minutes INT NOT NULL DEFAULT 30,
    ADD COLUMN scheduled_start_at DATETIME NULL,
    ADD COLUMN scheduled_end_at DATETIME NULL,
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0,
    ADD CONSTRAINT chk_care_tasks_duration_positive CHECK (duration_minutes > 0);

CREATE INDEX idx_care_tasks_hh_assignee_window
    ON care_tasks (household_id, assigned_to, status, scheduled_start_at, scheduled_end_at);

-- 4. Tạo bảng care_task_items (1 CareTask -> N công việc snapshot)
CREATE TABLE care_task_items (
    id BIGINT NOT NULL AUTO_INCREMENT,
    care_task_id BIGINT NOT NULL,
    catalog_id BIGINT NULL,
    item_name_snapshot VARCHAR(150) NOT NULL,
    task_type_snapshot VARCHAR(30) NULL,
    duration_minutes_snapshot INT NOT NULL,
    sort_order INT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_cti_care_task
        FOREIGN KEY (care_task_id) REFERENCES care_tasks (id)
        ON DELETE CASCADE,
    CONSTRAINT fk_cti_catalog
        FOREIGN KEY (catalog_id) REFERENCES care_task_catalog (id)
        ON DELETE SET NULL,
    CONSTRAINT chk_cti_duration_positive CHECK (duration_minutes_snapshot > 0),
    CONSTRAINT chk_cti_sort_order CHECK (sort_order >= 1)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_cti_task_order
    ON care_task_items (care_task_id, sort_order);

-- 5. Mở rộng care_logs (cột nullable, không thay đổi 22 bản ghi cũ)
ALTER TABLE care_logs
    ADD COLUMN duration_minutes_snapshot INT NULL,
    ADD COLUMN actual_start_at DATETIME NULL,
    ADD COLUMN actual_end_at DATETIME NULL,
    ADD COLUMN items_summary_snapshot VARCHAR(500) NULL;

-- 6. Backfill an toàn cho dữ liệu care_tasks cũ
-- 6.1. Backfill scheduled_start_at và scheduled_end_at (xử lý được lịch qua nửa đêm; chỉ cập nhật khi có đủ ngày và giờ)
UPDATE care_tasks
SET scheduled_start_at = TIMESTAMP(COALESCE(next_occurrence_date, start_date), scheduled_time),
    scheduled_end_at = DATE_ADD(TIMESTAMP(COALESCE(next_occurrence_date, start_date), scheduled_time), INTERVAL duration_minutes MINUTE)
WHERE scheduled_start_at IS NULL
  AND COALESCE(next_occurrence_date, start_date) IS NOT NULL
  AND scheduled_time IS NOT NULL;

-- 6.2. Backfill care_task_items (1 item cho mỗi care_task cũ chưa có item, giữ nguyên tên, loại và thời lượng)
INSERT INTO care_task_items (
    care_task_id,
    catalog_id,
    item_name_snapshot,
    task_type_snapshot,
    duration_minutes_snapshot,
    sort_order,
    created_at
)
SELECT ct.id,
       NULL,
       ct.title,
       ct.task_type,
       ct.duration_minutes,
       1,
       ct.created_at
FROM care_tasks ct
WHERE NOT EXISTS (
    SELECT 1 FROM care_task_items cti WHERE cti.care_task_id = ct.id
);
