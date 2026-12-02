CREATE TABLE admin_audit_logs (
    id BIGINT NOT NULL AUTO_INCREMENT,
    actor_id BIGINT NULL,
    actor_email VARCHAR(190) NOT NULL,
    actor_name VARCHAR(120) NOT NULL,
    action VARCHAR(50) NOT NULL,
    target_type VARCHAR(50) NOT NULL,
    target_id BIGINT NULL,
    result VARCHAR(20) NOT NULL,
    description VARCHAR(500) NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_admin_audit_logs_actor FOREIGN KEY (actor_id) REFERENCES users (id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_audit_logs_created_at
    ON admin_audit_logs (created_at);

CREATE INDEX idx_audit_logs_action_result_created
    ON admin_audit_logs (action, result, created_at);

CREATE INDEX idx_audit_logs_actor_email
    ON admin_audit_logs (actor_email);

CREATE INDEX idx_audit_logs_target
    ON admin_audit_logs (target_type, target_id);
