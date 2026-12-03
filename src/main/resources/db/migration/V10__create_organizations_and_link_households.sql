CREATE TABLE organizations (
    id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(50) NOT NULL,
    name VARCHAR(150) NOT NULL,
    type VARCHAR(30) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    phone VARCHAR(30) NULL,
    email VARCHAR(190) NULL,
    address VARCHAR(255) NULL,
    timezone VARCHAR(60) NOT NULL DEFAULT 'Asia/Ho_Chi_Minh',
    settings_json TEXT NULL,
    owner_user_id BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    archived_at TIMESTAMP NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_organizations_code UNIQUE (code),
    CONSTRAINT fk_organizations_owner FOREIGN KEY (owner_user_id) REFERENCES users (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_organizations_type_status
    ON organizations (type, status);

CREATE INDEX idx_organizations_owner_type_name
    ON organizations (owner_user_id, type, name);

ALTER TABLE households
    ADD COLUMN organization_id BIGINT NULL AFTER id;

INSERT INTO organizations (
    code,
    name,
    type,
    status,
    timezone,
    owner_user_id,
    created_at,
    updated_at,
    archived_at
)
SELECT
    CONCAT('HH-', LPAD(h.id, 6, '0')),
    h.name,
    'HOUSEHOLD',
    CASE
        WHEN h.status = 'DELETED' THEN 'ARCHIVED'
        WHEN h.status = 'LOCKED' THEN 'LOCKED'
        ELSE 'ACTIVE'
    END,
    'Asia/Ho_Chi_Minh',
    h.created_by,
    h.created_at,
    h.updated_at,
    h.archived_at
FROM households h
WHERE h.organization_id IS NULL
ORDER BY h.id ASC;

UPDATE households
SET organization_id = (
    SELECT o.id
    FROM organizations o
    WHERE o.code = CONCAT('HH-', LPAD(households.id, 6, '0'))
      AND o.type = 'HOUSEHOLD'
)
WHERE organization_id IS NULL;

ALTER TABLE households
    MODIFY COLUMN organization_id BIGINT NOT NULL;

ALTER TABLE households
    ADD CONSTRAINT uk_households_organization UNIQUE (organization_id);

ALTER TABLE households
    ADD CONSTRAINT fk_households_organization FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE RESTRICT;
