CREATE TABLE appointment_staff (
    id BIGINT NOT NULL AUTO_INCREMENT,
    appointment_id BIGINT NOT NULL,
    employee_id BIGINT NOT NULL,
    assignment_role VARCHAR(20) NOT NULL DEFAULT 'PRIMARY',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    assigned_by BIGINT NOT NULL,
    assigned_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    unassigned_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    active_guard TINYINT GENERATED ALWAYS AS (
        CASE WHEN status = 'ACTIVE' THEN 1 ELSE NULL END
    ),
    PRIMARY KEY (id),
    CONSTRAINT uk_as_appt_emp_active UNIQUE (appointment_id, employee_id, active_guard),
    CONSTRAINT fk_as_appointment FOREIGN KEY (appointment_id) REFERENCES appointments (id) ON DELETE CASCADE,
    CONSTRAINT fk_as_employee FOREIGN KEY (employee_id) REFERENCES employee_profiles (id) ON DELETE RESTRICT,
    CONSTRAINT fk_as_assigned_by FOREIGN KEY (assigned_by) REFERENCES users (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_as_employee_status
    ON appointment_staff (employee_id, status);

CREATE INDEX idx_as_appointment_status
    ON appointment_staff (appointment_id, status);
