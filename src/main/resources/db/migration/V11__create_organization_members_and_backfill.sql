CREATE TABLE organization_members (
    id BIGINT NOT NULL AUTO_INCREMENT,
    organization_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    member_role VARCHAR(30) NOT NULL DEFAULT 'MEMBER',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    joined_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    left_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_organization_members_org_user UNIQUE (organization_id, user_id),
    CONSTRAINT fk_om_organization FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE RESTRICT,
    CONSTRAINT fk_om_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_om_user_status
    ON organization_members (user_id, status);

CREATE INDEX idx_om_org_role_status
    ON organization_members (organization_id, member_role, status);

INSERT INTO organization_members (
    organization_id,
    user_id,
    member_role,
    status,
    joined_at,
    left_at,
    created_at,
    updated_at
)
SELECT
    h.organization_id,
    hm.user_id,
    CASE
        WHEN hm.role = 'OWNER' THEN 'OWNER'
        ELSE 'MEMBER'
    END,
    CASE
        WHEN hm.status = 'LEFT' THEN 'LEFT'
        WHEN hm.status = 'REMOVED' THEN 'REMOVED'
        ELSE 'ACTIVE'
    END,
    hm.joined_at,
    hm.left_at,
    hm.created_at,
    hm.updated_at
FROM household_members hm
JOIN households h ON h.id = hm.household_id
WHERE NOT EXISTS (
    SELECT 1
    FROM organization_members om
    WHERE om.organization_id = h.organization_id
      AND om.user_id = hm.user_id
)
ORDER BY hm.id ASC;

INSERT INTO organization_members (
    organization_id,
    user_id,
    member_role,
    status,
    joined_at,
    left_at,
    created_at,
    updated_at
)
SELECT
    o.id,
    o.owner_user_id,
    'OWNER',
    CASE
        WHEN o.status = 'ARCHIVED' THEN 'INACTIVE'
        ELSE 'ACTIVE'
    END,
    o.created_at,
    o.archived_at,
    o.created_at,
    o.updated_at
FROM organizations o
WHERE NOT EXISTS (
    SELECT 1
    FROM organization_members om
    WHERE om.organization_id = o.id
      AND om.user_id = o.owner_user_id
)
ORDER BY o.id ASC;
