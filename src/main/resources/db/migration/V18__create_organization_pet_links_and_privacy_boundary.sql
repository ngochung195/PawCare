CREATE TABLE organization_pet_links (
    id BIGINT NOT NULL AUTO_INCREMENT,
    organization_id BIGINT NOT NULL,
    pet_id BIGINT NOT NULL,
    relation_type VARCHAR(30) NOT NULL,
    access_scope VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    shared_allergies VARCHAR(500) NULL,
    shared_care_notes VARCHAR(1000) NULL,
    share_vaccinations BOOLEAN NOT NULL DEFAULT FALSE,
    ended_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    active_link_guard TINYINT GENERATED ALWAYS AS (
        CASE WHEN status = 'ACTIVE' THEN 1 ELSE NULL END
    ),
    PRIMARY KEY (id),
    CONSTRAINT uk_opl_org_pet_active UNIQUE (organization_id, pet_id, active_link_guard),
    CONSTRAINT chk_opl_relation_scope CHECK (
        (relation_type = 'MANAGED_BY_HOUSEHOLD' AND access_scope = 'FULL')
        OR (relation_type = 'SERVICED_BY_SHOP' AND access_scope IN ('SERVICE_BASIC', 'FULL'))
        OR (relation_type = 'OWNED_BY_RETAIL' AND access_scope IN ('FULL', 'SERVICE_BASIC'))
    ),
    CONSTRAINT fk_opl_organization FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE RESTRICT,
    CONSTRAINT fk_opl_pet FOREIGN KEY (pet_id) REFERENCES pets (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_opl_org_status
    ON organization_pet_links (organization_id, status);

CREATE INDEX idx_opl_pet_status
    ON organization_pet_links (pet_id, status);

-- Backfill 1: All existing HOUSEHOLD pets -> MANAGED_BY_HOUSEHOLD + FULL (preserving Pet IDs)
INSERT INTO organization_pet_links (
    organization_id, pet_id, relation_type, access_scope, status,
    shared_allergies, shared_care_notes, share_vaccinations, ended_at, created_at, updated_at
)
SELECT h.organization_id, p.id, 'MANAGED_BY_HOUSEHOLD', 'FULL', 'ACTIVE',
       NULL, NULL, TRUE, NULL, p.created_at, p.updated_at
FROM pets p
JOIN households h ON h.id = p.household_id
WHERE p.household_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM organization_pet_links l
      WHERE l.organization_id = h.organization_id
        AND l.pet_id = p.id
        AND l.status = 'ACTIVE'
  );

-- Backfill 2: All existing Shop CUSTOMER pets -> SERVICED_BY_SHOP + SERVICE_BASIC
INSERT INTO organization_pet_links (
    organization_id, pet_id, relation_type, access_scope, status,
    shared_allergies, shared_care_notes, share_vaccinations, ended_at, created_at, updated_at
)
SELECT p.organization_id, p.id, 'SERVICED_BY_SHOP', 'SERVICE_BASIC', 'ACTIVE',
       NULL, NULL, FALSE, NULL, p.created_at, p.updated_at
FROM pets p
WHERE p.household_id IS NULL
  AND p.organization_id IS NOT NULL
  AND p.customer_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM organization_pet_links l
      WHERE l.organization_id = p.organization_id
        AND l.pet_id = p.id
        AND l.status = 'ACTIVE'
  );

-- Backfill 3: All existing Organization-owned retail pets -> OWNED_BY_RETAIL + FULL
INSERT INTO organization_pet_links (
    organization_id, pet_id, relation_type, access_scope, status,
    shared_allergies, shared_care_notes, share_vaccinations, ended_at, created_at, updated_at
)
SELECT p.organization_id, p.id, 'OWNED_BY_RETAIL', 'FULL', 'ACTIVE',
       NULL, NULL, TRUE, NULL, p.created_at, p.updated_at
FROM pets p
WHERE p.household_id IS NULL
  AND p.organization_id IS NOT NULL
  AND p.customer_id IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM organization_pet_links l
      WHERE l.organization_id = p.organization_id
        AND l.pet_id = p.id
        AND l.status = 'ACTIVE'
  );
