CREATE TABLE care_task_step_templates (
    id BIGINT NOT NULL AUTO_INCREMENT,
    catalog_id BIGINT NOT NULL,
    step_order INT NOT NULL,
    title VARCHAR(150) NOT NULL,
    instructions VARCHAR(1000) NULL,
    estimated_minutes INT NOT NULL DEFAULT 5,
    require_photo BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT chk_step_order_positive CHECK (step_order > 0),
    CONSTRAINT chk_step_minutes_nonneg CHECK (estimated_minutes >= 0),
    CONSTRAINT fk_step_catalog FOREIGN KEY (catalog_id) REFERENCES care_task_catalog (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_step_catalog_order
    ON care_task_step_templates (catalog_id, step_order);

-- Seed 7 canonical steps for System Catalog 'SYS-BATH' (Tắm) – idempotent
INSERT INTO care_task_step_templates (catalog_id, step_order, title, instructions, estimated_minutes, require_photo)
SELECT c.id, 1, 'Kiểm tra tình trạng lông', 'Quan sát da, độ rối lông, vết trầy xước hoặc ký sinh trùng trước khi tắm.', 5, TRUE
FROM care_task_catalog c
WHERE c.organization_id IS NULL AND c.code = 'SYS-BATH'
  AND NOT EXISTS (SELECT 1 FROM care_task_step_templates s WHERE s.catalog_id = c.id AND s.step_order = 1);

INSERT INTO care_task_step_templates (catalog_id, step_order, title, instructions, estimated_minutes, require_photo)
SELECT c.id, 2, 'Chải lông', 'Chải gỡ rối nhẹ nhàng và loại bỏ lông rụng trước khi tiếp xúc với nước.', 5, FALSE
FROM care_task_catalog c
WHERE c.organization_id IS NULL AND c.code = 'SYS-BATH'
  AND NOT EXISTS (SELECT 1 FROM care_task_step_templates s WHERE s.catalog_id = c.id AND s.step_order = 2);

INSERT INTO care_task_step_templates (catalog_id, step_order, title, instructions, estimated_minutes, require_photo)
SELECT c.id, 3, 'Làm ướt', 'Dùng nước ấm vừa phải làm ướt đều toàn thân, tránh xịt trực tiếp vào mắt và tai.', 5, FALSE
FROM care_task_catalog c
WHERE c.organization_id IS NULL AND c.code = 'SYS-BATH'
  AND NOT EXISTS (SELECT 1 FROM care_task_step_templates s WHERE s.catalog_id = c.id AND s.step_order = 3);

INSERT INTO care_task_step_templates (catalog_id, step_order, title, instructions, estimated_minutes, require_photo)
SELECT c.id, 4, 'Tắm', 'Thoa sữa tắm chuyên dụng phù hợp loại da lông và massage nhẹ nhàng.', 10, FALSE
FROM care_task_catalog c
WHERE c.organization_id IS NULL AND c.code = 'SYS-BATH'
  AND NOT EXISTS (SELECT 1 FROM care_task_step_templates s WHERE s.catalog_id = c.id AND s.step_order = 4);

INSERT INTO care_task_step_templates (catalog_id, step_order, title, instructions, estimated_minutes, require_photo)
SELECT c.id, 5, 'Xả sạch', 'Xả kỹ toàn bộ bọt sữa tắm bằng nước ấm để tránh kích ứng da.', 5, FALSE
FROM care_task_catalog c
WHERE c.organization_id IS NULL AND c.code = 'SYS-BATH'
  AND NOT EXISTS (SELECT 1 FROM care_task_step_templates s WHERE s.catalog_id = c.id AND s.step_order = 5);

INSERT INTO care_task_step_templates (catalog_id, step_order, title, instructions, estimated_minutes, require_photo)
SELECT c.id, 6, 'Sấy', 'Thấm khô bằng khăn mềm rồi sấy gió ấm kết hợp chải tơi lông.', 10, FALSE
FROM care_task_catalog c
WHERE c.organization_id IS NULL AND c.code = 'SYS-BATH'
  AND NOT EXISTS (SELECT 1 FROM care_task_step_templates s WHERE s.catalog_id = c.id AND s.step_order = 6);

INSERT INTO care_task_step_templates (catalog_id, step_order, title, instructions, estimated_minutes, require_photo)
SELECT c.id, 7, 'Kiểm tra hoàn thiện', 'Kiểm tra độ khô ráo, mùi hương và chụp ảnh thành phẩm trước khi bàn giao.', 5, TRUE
FROM care_task_catalog c
WHERE c.organization_id IS NULL AND c.code = 'SYS-BATH'
  AND NOT EXISTS (SELECT 1 FROM care_task_step_templates s WHERE s.catalog_id = c.id AND s.step_order = 7);

-- Seed canonical steps for System Catalog 'SYS-GROOM' (Cắt tỉa lông)
INSERT INTO care_task_step_templates (catalog_id, step_order, title, instructions, estimated_minutes, require_photo)
SELECT c.id, 1, 'Tư vấn & chụp ảnh trước khi cắt', 'Xác nhận kiểu cắt với chủ thú cưng và chụp ảnh hiện trạng ban đầu.', 10, TRUE
FROM care_task_catalog c
WHERE c.organization_id IS NULL AND c.code = 'SYS-GROOM'
  AND NOT EXISTS (SELECT 1 FROM care_task_step_templates s WHERE s.catalog_id = c.id AND s.step_order = 1);

INSERT INTO care_task_step_templates (catalog_id, step_order, title, instructions, estimated_minutes, require_photo)
SELECT c.id, 2, 'Cắt tỉa tạo dáng', 'Cắt tỉa gọn gàng phần thân, chân, mặt và vùng vệ sinh theo đúng giống.', 40, FALSE
FROM care_task_catalog c
WHERE c.organization_id IS NULL AND c.code = 'SYS-GROOM'
  AND NOT EXISTS (SELECT 1 FROM care_task_step_templates s WHERE s.catalog_id = c.id AND s.step_order = 2);

INSERT INTO care_task_step_templates (catalog_id, step_order, title, instructions, estimated_minutes, require_photo)
SELECT c.id, 3, 'Chải hoàn thiện & chụp ảnh sau cắt', 'Chỉnh sửa chi tiết nhỏ và chụp ảnh hoàn thiện gửi chủ thú cưng.', 10, TRUE
FROM care_task_catalog c
WHERE c.organization_id IS NULL AND c.code = 'SYS-GROOM'
  AND NOT EXISTS (SELECT 1 FROM care_task_step_templates s WHERE s.catalog_id = c.id AND s.step_order = 3);

-- Seed canonical steps for System Catalog 'SYS-NAIL' (Cắt móng)
INSERT INTO care_task_step_templates (catalog_id, step_order, title, instructions, estimated_minutes, require_photo)
SELECT c.id, 1, 'Kiểm tra chiều dài móng & tủy móng', 'Xác định vị trí mạch máu để cắt an toàn.', 5, FALSE
FROM care_task_catalog c
WHERE c.organization_id IS NULL AND c.code = 'SYS-NAIL'
  AND NOT EXISTS (SELECT 1 FROM care_task_step_templates s WHERE s.catalog_id = c.id AND s.step_order = 1);

INSERT INTO care_task_step_templates (catalog_id, step_order, title, instructions, estimated_minutes, require_photo)
SELECT c.id, 2, 'Cắt & mài tròn đầu móng', 'Cắt gọn và mài mịn cạnh sắc để không gây trầy xước.', 10, FALSE
FROM care_task_catalog c
WHERE c.organization_id IS NULL AND c.code = 'SYS-NAIL'
  AND NOT EXISTS (SELECT 1 FROM care_task_step_templates s WHERE s.catalog_id = c.id AND s.step_order = 2);
