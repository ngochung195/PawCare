-- ============================================================================
-- Prompt 22.4.2: Household Care Task Steps (Checklist) & Care Task Photos
-- Safe additive migration + non-destructive backfill for existing PENDING tasks
-- ============================================================================

-- 1. Tạo bảng care_task_steps (snapshot bước thực hiện theo CareTask & occurrence_date)
CREATE TABLE care_task_steps (
    id BIGINT NOT NULL AUTO_INCREMENT,
    household_id BIGINT NOT NULL,
    care_task_id BIGINT NOT NULL,
    care_task_item_id BIGINT NULL,
    care_log_id BIGINT NULL,
    occurrence_date DATE NOT NULL,
    step_order INT NOT NULL,
    item_name_snapshot VARCHAR(150) NULL,
    title_snapshot VARCHAR(150) NOT NULL,
    instructions_snapshot VARCHAR(1000) NULL,
    estimated_minutes_snapshot INT NULL,
    require_photo_snapshot BOOLEAN NOT NULL DEFAULT FALSE,
    is_ad_hoc BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    performed_by_user_id BIGINT NULL,
    performed_at TIMESTAMP NULL,
    notes VARCHAR(1000) NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_cts_household
        FOREIGN KEY (household_id) REFERENCES households (id)
        ON DELETE CASCADE,
    CONSTRAINT fk_cts_care_task
        FOREIGN KEY (care_task_id) REFERENCES care_tasks (id)
        ON DELETE CASCADE,
    CONSTRAINT fk_cts_care_task_item
        FOREIGN KEY (care_task_item_id) REFERENCES care_task_items (id)
        ON DELETE SET NULL,
    CONSTRAINT fk_cts_care_log
        FOREIGN KEY (care_log_id) REFERENCES care_logs (id)
        ON DELETE SET NULL,
    CONSTRAINT fk_cts_performed_by
        FOREIGN KEY (performed_by_user_id) REFERENCES users (id)
        ON DELETE SET NULL,
    CONSTRAINT chk_cts_step_order CHECK (step_order >= 1),
    CONSTRAINT chk_cts_status CHECK (status IN ('PENDING', 'COMPLETED', 'SKIPPED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_cts_task_occ_order
    ON care_task_steps (care_task_id, occurrence_date, step_order);

CREATE INDEX idx_cts_care_log
    ON care_task_steps (care_log_id);

CREATE INDEX idx_cts_household
    ON care_task_steps (household_id);

-- 2. Tạo bảng care_task_photos (metadata ảnh minh chứng riêng tư BEFORE/AFTER/OTHER)
CREATE TABLE care_task_photos (
    id BIGINT NOT NULL AUTO_INCREMENT,
    household_id BIGINT NOT NULL,
    care_task_id BIGINT NOT NULL,
    care_task_step_id BIGINT NULL,
    care_log_id BIGINT NULL,
    pet_id BIGINT NOT NULL,
    occurrence_date DATE NOT NULL,
    image_type VARCHAR(20) NOT NULL DEFAULT 'OTHER',
    storage_provider VARCHAR(30) NOT NULL DEFAULT 'LOCAL',
    object_key VARCHAR(255) NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    file_size BIGINT NOT NULL,
    caption VARCHAR(255) NULL,
    uploaded_by BIGINT NOT NULL,
    uploaded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_ctp_household
        FOREIGN KEY (household_id) REFERENCES households (id)
        ON DELETE CASCADE,
    CONSTRAINT fk_ctp_care_task
        FOREIGN KEY (care_task_id) REFERENCES care_tasks (id)
        ON DELETE CASCADE,
    CONSTRAINT fk_ctp_step
        FOREIGN KEY (care_task_step_id) REFERENCES care_task_steps (id)
        ON DELETE SET NULL,
    CONSTRAINT fk_ctp_care_log
        FOREIGN KEY (care_log_id) REFERENCES care_logs (id)
        ON DELETE SET NULL,
    CONSTRAINT fk_ctp_pet
        FOREIGN KEY (pet_id) REFERENCES pets (id)
        ON DELETE CASCADE,
    CONSTRAINT fk_ctp_uploaded_by
        FOREIGN KEY (uploaded_by) REFERENCES users (id)
        ON DELETE RESTRICT,
    CONSTRAINT chk_ctp_image_type CHECK (image_type IN ('BEFORE', 'AFTER', 'OTHER')),
    CONSTRAINT chk_ctp_storage_provider CHECK (storage_provider IN ('LOCAL', 'CLOUDINARY', 'S3')),
    CONSTRAINT chk_ctp_file_size CHECK (file_size > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_ctp_hh_task_occ
    ON care_task_photos (household_id, care_task_id, occurrence_date, uploaded_at);

CREATE INDEX idx_ctp_care_log
    ON care_task_photos (care_log_id);

CREATE INDEX idx_ctp_pet
    ON care_task_photos (pet_id, uploaded_at);

-- 3. Mở rộng care_logs (cột nullable lưu tóm tắt checklist, không ảnh hưởng dữ liệu cũ)
ALTER TABLE care_logs
    ADD COLUMN steps_summary_snapshot VARCHAR(500) NULL;

-- 4. Backfill an toàn bước mặc định cho các CareTask PENDING hiện có gắn với Catalog
INSERT INTO care_task_steps (
    household_id,
    care_task_id,
    care_task_item_id,
    care_log_id,
    occurrence_date,
    step_order,
    item_name_snapshot,
    title_snapshot,
    instructions_snapshot,
    estimated_minutes_snapshot,
    require_photo_snapshot,
    is_ad_hoc,
    status,
    created_at,
    updated_at
)
SELECT
    ct.household_id,
    ct.id,
    cti.id,
    NULL,
    ct.next_occurrence_date,
    ROW_NUMBER() OVER (PARTITION BY ct.id ORDER BY cti.sort_order ASC, st.step_order ASC, st.id ASC),
    cti.item_name_snapshot,
    st.title,
    st.instructions,
    st.estimated_minutes,
    st.require_photo,
    FALSE,
    'PENDING',
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP
FROM care_tasks ct
JOIN care_task_items cti ON cti.care_task_id = ct.id AND cti.catalog_id IS NOT NULL
JOIN care_task_step_templates st ON st.catalog_id = cti.catalog_id
WHERE ct.status = 'PENDING'
  AND ct.next_occurrence_date IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM care_task_steps existing
      WHERE existing.care_task_id = ct.id
        AND existing.occurrence_date = ct.next_occurrence_date
  );
