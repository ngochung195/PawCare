-- ============================================================================
-- Prompt 20: Care Execution & Care Step Instance
-- Snapshots step templates into immutable execution instances per AppointmentTask
-- ============================================================================

CREATE TABLE care_step_instances (
    id BIGINT NOT NULL AUTO_INCREMENT,
    appointment_task_id BIGINT NOT NULL,
    step_order INT NOT NULL,
    title_snapshot VARCHAR(150) NOT NULL,
    instructions_snapshot VARCHAR(1000) NULL,
    require_photo_snapshot BOOLEAN NOT NULL DEFAULT FALSE,
    is_required BOOLEAN NOT NULL DEFAULT TRUE,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    is_ad_hoc BOOLEAN NOT NULL DEFAULT FALSE,
    performed_by_user_id BIGINT NULL,
    performed_at TIMESTAMP NULL,
    notes VARCHAR(1000) NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_csi_appointment_task
        FOREIGN KEY (appointment_task_id) REFERENCES appointment_tasks (id)
        ON DELETE CASCADE,
    CONSTRAINT fk_csi_performed_by
        FOREIGN KEY (performed_by_user_id) REFERENCES users (id)
        ON DELETE SET NULL,
    CONSTRAINT chk_csi_step_order CHECK (step_order >= 1),
    CONSTRAINT chk_csi_status CHECK (status IN ('PENDING', 'IN_PROGRESS', 'COMPLETED', 'SKIPPED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_csi_task_order
    ON care_step_instances (appointment_task_id, step_order);

CREATE INDEX idx_csi_task_status
    ON care_step_instances (appointment_task_id, status);
