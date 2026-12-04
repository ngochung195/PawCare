CREATE TABLE org_join_requests (
    id BIGINT NOT NULL AUTO_INCREMENT,
    organization_id BIGINT NOT NULL,
    invite_code_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    message VARCHAR(500) NULL,
    reviewed_by BIGINT NULL,
    reviewed_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    pending_guard TINYINT GENERATED ALWAYS AS (CASE WHEN status = 'PENDING' THEN 1 ELSE NULL END),
    PRIMARY KEY (id),
    CONSTRAINT uk_ojr_org_user_pending UNIQUE (organization_id, user_id, pending_guard),
    CONSTRAINT fk_ojr_organization FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE RESTRICT,
    CONSTRAINT fk_ojr_invite_code FOREIGN KEY (invite_code_id) REFERENCES org_invite_codes (id) ON DELETE RESTRICT,
    CONSTRAINT fk_ojr_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_ojr_reviewed_by FOREIGN KEY (reviewed_by) REFERENCES users (id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_ojr_org_status_created
    ON org_join_requests (organization_id, status, created_at);

CREATE INDEX idx_ojr_user_created
    ON org_join_requests (user_id, created_at);
