-- ============================================================================
-- Prompt 21: File Storage & Care Photos
-- Protected service photos linked to Organization, Appointment, Task, Step & Pet
-- ============================================================================

CREATE TABLE care_photos (
    id BIGINT NOT NULL AUTO_INCREMENT,
    organization_id BIGINT NOT NULL,
    appointment_id BIGINT NOT NULL,
    appointment_task_id BIGINT NULL,
    care_step_instance_id BIGINT NULL,
    pet_id BIGINT NOT NULL,
    image_type VARCHAR(20) NOT NULL DEFAULT 'OTHER',
    storage_provider VARCHAR(30) NOT NULL DEFAULT 'LOCAL',
    object_key VARCHAR(255) NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    file_size BIGINT NOT NULL,
    uploaded_by BIGINT NOT NULL,
    uploaded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_cp_organization
        FOREIGN KEY (organization_id) REFERENCES organizations (id)
        ON DELETE CASCADE,
    CONSTRAINT fk_cp_appointment
        FOREIGN KEY (appointment_id) REFERENCES appointments (id)
        ON DELETE CASCADE,
    CONSTRAINT fk_cp_task
        FOREIGN KEY (appointment_task_id) REFERENCES appointment_tasks (id)
        ON DELETE SET NULL,
    CONSTRAINT fk_cp_step
        FOREIGN KEY (care_step_instance_id) REFERENCES care_step_instances (id)
        ON DELETE SET NULL,
    CONSTRAINT fk_cp_pet
        FOREIGN KEY (pet_id) REFERENCES pets (id)
        ON DELETE CASCADE,
    CONSTRAINT fk_cp_uploaded_by
        FOREIGN KEY (uploaded_by) REFERENCES users (id)
        ON DELETE RESTRICT,
    CONSTRAINT chk_cp_image_type CHECK (image_type IN ('BEFORE', 'AFTER', 'OTHER')),
    CONSTRAINT chk_cp_storage_provider CHECK (storage_provider IN ('LOCAL', 'CLOUDINARY', 'S3')),
    CONSTRAINT chk_cp_file_size CHECK (file_size > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_cp_org_appointment
    ON care_photos (organization_id, appointment_id, uploaded_at);

CREATE INDEX idx_cp_step
    ON care_photos (care_step_instance_id);

CREATE INDEX idx_cp_pet
    ON care_photos (pet_id, uploaded_at);
