CREATE TABLE employee_profiles (
    id BIGINT NOT NULL AUTO_INCREMENT,
    organization_id BIGINT NOT NULL,
    user_id BIGINT NULL,
    organization_member_id BIGINT NULL,
    employee_code VARCHAR(40) NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    phone VARCHAR(30) NULL,
    email VARCHAR(180) NULL,
    job_title VARCHAR(100) NULL,
    employment_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    hired_at DATE NULL,
    resigned_at DATE NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_employee_org_code UNIQUE (organization_id, employee_code),
    CONSTRAINT uk_employee_org_user UNIQUE (organization_id, user_id),
    CONSTRAINT uk_employee_org_member UNIQUE (organization_member_id),
    CONSTRAINT fk_employee_organization FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE RESTRICT,
    CONSTRAINT fk_employee_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_employee_org_member FOREIGN KEY (organization_member_id) REFERENCES organization_members (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_employee_org_status
    ON employee_profiles (organization_id, employment_status);

CREATE INDEX idx_employee_user
    ON employee_profiles (user_id);
