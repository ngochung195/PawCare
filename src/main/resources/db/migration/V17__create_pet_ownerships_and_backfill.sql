CREATE TABLE pet_ownerships (
    id BIGINT NOT NULL AUTO_INCREMENT,
    pet_id BIGINT NOT NULL,
    owner_type VARCHAR(20) NOT NULL,
    household_id BIGINT NULL,
    customer_id BIGINT NULL,
    organization_id BIGINT NULL,
    is_primary BOOLEAN NOT NULL DEFAULT TRUE,
    start_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    end_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    active_primary_guard TINYINT GENERATED ALWAYS AS (
        CASE WHEN is_primary = TRUE AND end_at IS NULL THEN 1 ELSE NULL END
    ),
    PRIMARY KEY (id),
    CONSTRAINT uk_po_pet_active_primary UNIQUE (pet_id, active_primary_guard),
    CONSTRAINT chk_po_owner_type_fk CHECK (
        (owner_type = 'HOUSEHOLD' AND household_id IS NOT NULL AND customer_id IS NULL AND organization_id IS NULL)
        OR (owner_type = 'CUSTOMER' AND customer_id IS NOT NULL AND household_id IS NULL AND organization_id IS NULL)
        OR (owner_type = 'ORGANIZATION' AND organization_id IS NOT NULL AND household_id IS NULL AND customer_id IS NULL)
    ),
    CONSTRAINT fk_po_pet FOREIGN KEY (pet_id) REFERENCES pets (id) ON DELETE RESTRICT,
    CONSTRAINT fk_po_household FOREIGN KEY (household_id) REFERENCES households (id) ON DELETE RESTRICT,
    CONSTRAINT fk_po_customer FOREIGN KEY (customer_id) REFERENCES customers (id) ON DELETE RESTRICT,
    CONSTRAINT fk_po_organization FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_po_pet_history
    ON pet_ownerships (pet_id, end_at, start_at);

CREATE INDEX idx_po_household
    ON pet_ownerships (household_id, end_at);

CREATE INDEX idx_po_customer
    ON pet_ownerships (customer_id, end_at);

CREATE INDEX idx_po_organization
    ON pet_ownerships (organization_id, end_at);

-- Backfill all existing HOUSEHOLD pets into pet_ownerships (idempotent, preserves all Pet IDs & relations)
INSERT INTO pet_ownerships (pet_id, owner_type, household_id, customer_id, organization_id, is_primary, start_at, end_at, created_at)
SELECT p.id, 'HOUSEHOLD', p.household_id, NULL, NULL, TRUE, p.created_at, NULL, p.created_at
FROM pets p
WHERE p.household_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM pet_ownerships po
      WHERE po.pet_id = p.id AND po.is_primary = TRUE AND po.end_at IS NULL
  );

-- Backfill all existing CUSTOMER pets into pet_ownerships (idempotent)
INSERT INTO pet_ownerships (pet_id, owner_type, household_id, customer_id, organization_id, is_primary, start_at, end_at, created_at)
SELECT p.id, 'CUSTOMER', NULL, p.customer_id, NULL, TRUE, p.created_at, NULL, p.created_at
FROM pets p
WHERE p.household_id IS NULL
  AND p.customer_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM pet_ownerships po
      WHERE po.pet_id = p.id AND po.is_primary = TRUE AND po.end_at IS NULL
  );
