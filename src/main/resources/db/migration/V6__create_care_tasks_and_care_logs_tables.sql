CREATE TABLE care_tasks (
    id BIGINT NOT NULL AUTO_INCREMENT,
    household_id BIGINT NOT NULL,
    pet_id BIGINT NOT NULL,
    title VARCHAR(150) NOT NULL,
    task_type VARCHAR(30) NOT NULL,
    description TEXT NULL,
    priority VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    recurrence_type VARCHAR(20) NOT NULL DEFAULT 'NONE',
    recurrence_interval INT NOT NULL DEFAULT 1,
    start_date DATE NOT NULL,
    end_date DATE NULL,
    next_occurrence_date DATE NULL,
    scheduled_time TIME NOT NULL,
    assigned_to BIGINT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_by BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_care_tasks_household FOREIGN KEY (household_id) REFERENCES households (id) ON DELETE RESTRICT,
    CONSTRAINT fk_care_tasks_pet FOREIGN KEY (pet_id) REFERENCES pets (id) ON DELETE RESTRICT,
    CONSTRAINT fk_care_tasks_assigned_to FOREIGN KEY (assigned_to) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_care_tasks_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_care_tasks_interval CHECK (recurrence_interval >= 1),
    CONSTRAINT chk_care_tasks_date_order CHECK (end_date IS NULL OR end_date >= start_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_care_tasks_household_status_next
    ON care_tasks (household_id, status, next_occurrence_date);

CREATE INDEX idx_care_tasks_pet_status
    ON care_tasks (pet_id, status);

CREATE TABLE care_logs (
    id BIGINT NOT NULL AUTO_INCREMENT,
    household_id BIGINT NOT NULL,
    care_task_id BIGINT NOT NULL,
    pet_id BIGINT NOT NULL,
    occurrence_date DATE NOT NULL,
    scheduled_at TIMESTAMP NULL,
    task_title_snapshot VARCHAR(150) NOT NULL,
    task_type_snapshot VARCHAR(30) NOT NULL,
    status VARCHAR(20) NOT NULL,
    performed_by BIGINT NOT NULL,
    performed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    notes TEXT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_care_logs_task_occurrence UNIQUE (care_task_id, occurrence_date),
    CONSTRAINT fk_care_logs_household FOREIGN KEY (household_id) REFERENCES households (id) ON DELETE RESTRICT,
    CONSTRAINT fk_care_logs_task FOREIGN KEY (care_task_id) REFERENCES care_tasks (id) ON DELETE RESTRICT,
    CONSTRAINT fk_care_logs_pet FOREIGN KEY (pet_id) REFERENCES pets (id) ON DELETE RESTRICT,
    CONSTRAINT fk_care_logs_performed_by FOREIGN KEY (performed_by) REFERENCES users (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_care_logs_household_performed
    ON care_logs (household_id, performed_at);

CREATE INDEX idx_care_logs_pet_occurrence
    ON care_logs (pet_id, occurrence_date);
