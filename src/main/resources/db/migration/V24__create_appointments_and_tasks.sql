CREATE TABLE appointments (
    id BIGINT NOT NULL AUTO_INCREMENT,
    organization_id BIGINT NOT NULL,
    customer_id BIGINT NOT NULL,
    pet_id BIGINT NOT NULL,
    start_at DATETIME NOT NULL,
    end_at DATETIME NOT NULL,
    total_duration_minutes INT NOT NULL,
    estimated_total_price DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    notes VARCHAR(1000) NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_by BIGINT NOT NULL,
    updated_by BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT chk_appt_time_range CHECK (end_at > start_at),
    CONSTRAINT chk_appt_duration CHECK (total_duration_minutes > 0),
    CONSTRAINT chk_appt_price CHECK (estimated_total_price >= 0),
    CONSTRAINT fk_appt_organization FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE RESTRICT,
    CONSTRAINT fk_appt_customer FOREIGN KEY (customer_id) REFERENCES customers (id) ON DELETE RESTRICT,
    CONSTRAINT fk_appt_pet FOREIGN KEY (pet_id) REFERENCES pets (id) ON DELETE RESTRICT,
    CONSTRAINT fk_appt_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_appt_updated_by FOREIGN KEY (updated_by) REFERENCES users (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_appt_org_start_status
    ON appointments (organization_id, start_at, status);

CREATE INDEX idx_appt_org_customer
    ON appointments (organization_id, customer_id);

CREATE INDEX idx_appt_org_pet
    ON appointments (organization_id, pet_id);

CREATE TABLE appointment_tasks (
    id BIGINT NOT NULL AUTO_INCREMENT,
    appointment_id BIGINT NOT NULL,
    catalog_id BIGINT NULL,
    task_name_snapshot VARCHAR(150) NOT NULL,
    duration_minutes_snapshot INT NOT NULL,
    price_snapshot DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
    sort_order INT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT chk_at_duration CHECK (duration_minutes_snapshot > 0),
    CONSTRAINT chk_at_price CHECK (price_snapshot >= 0),
    CONSTRAINT chk_at_sort_order CHECK (sort_order > 0),
    CONSTRAINT fk_at_appointment FOREIGN KEY (appointment_id) REFERENCES appointments (id) ON DELETE CASCADE,
    CONSTRAINT fk_at_catalog FOREIGN KEY (catalog_id) REFERENCES care_task_catalog (id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_at_appointment_order
    ON appointment_tasks (appointment_id, sort_order);
