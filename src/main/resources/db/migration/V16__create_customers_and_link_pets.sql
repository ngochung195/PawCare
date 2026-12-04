CREATE TABLE customers (
    id BIGINT NOT NULL AUTO_INCREMENT,
    organization_id BIGINT NOT NULL,
    user_id BIGINT NULL,
    full_name VARCHAR(150) NOT NULL,
    phone VARCHAR(30) NOT NULL,
    email VARCHAR(150) NULL,
    address VARCHAR(255) NULL,
    notes TEXT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_by BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_customers_org_phone UNIQUE (organization_id, phone),
    CONSTRAINT fk_customers_organization FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE RESTRICT,
    CONSTRAINT fk_customers_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_customers_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_customers_org_status_name
    ON customers (organization_id, status, full_name);

-- Extend pets to support Pet Shop Customer pets while preserving 100% Household Pet compatibility
ALTER TABLE pets MODIFY COLUMN household_id BIGINT NULL;

ALTER TABLE pets ADD COLUMN organization_id BIGINT NULL;

ALTER TABLE pets ADD COLUMN customer_id BIGINT NULL;

UPDATE pets
SET organization_id = (
    SELECT h.organization_id FROM households h WHERE h.id = pets.household_id
)
WHERE organization_id IS NULL AND household_id IS NOT NULL;

ALTER TABLE pets
    ADD CONSTRAINT fk_pets_organization FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE RESTRICT;

ALTER TABLE pets
    ADD CONSTRAINT fk_pets_customer FOREIGN KEY (customer_id) REFERENCES customers (id) ON DELETE RESTRICT;

CREATE INDEX idx_pets_org_customer
    ON pets (organization_id, customer_id, status);
