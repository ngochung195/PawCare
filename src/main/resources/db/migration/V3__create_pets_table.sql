-- Phase 3: Pets table

CREATE TABLE IF NOT EXISTS pets (
    id BIGINT NOT NULL AUTO_INCREMENT,
    household_id BIGINT NOT NULL,
    name VARCHAR(100) NOT NULL,
    avatar_url VARCHAR(500) NULL,
    species VARCHAR(40) NOT NULL,
    breed VARCHAR(100) NULL,
    gender VARCHAR(20) NOT NULL DEFAULT 'UNKNOWN',
    birth_date DATE NULL,
    weight_kg DECIMAL(5,2) NULL,
    coat_color VARCHAR(80) NULL,
    description VARCHAR(500) NULL,
    notes TEXT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    archived_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT pk_pets PRIMARY KEY (id),
    CONSTRAINT fk_pets_household FOREIGN KEY (household_id) REFERENCES households(id) ON DELETE RESTRICT,
    CONSTRAINT chk_pets_weight CHECK (weight_kg IS NULL OR weight_kg > 0),
    INDEX idx_pets_household_status (household_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
