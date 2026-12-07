-- Prompt 23: Extend admin_audit_logs for Multi-Organization Audit Log
-- Preserves all existing columns (actor_id, actor_email, actor_name, action, target_type, target_id, result, description, created_at)
-- and all existing audit records without deleting or duplicating columns.

ALTER TABLE admin_audit_logs
    MODIFY COLUMN action VARCHAR(80) NOT NULL;

ALTER TABLE admin_audit_logs
    ADD COLUMN organization_id BIGINT NULL,
    ADD COLUMN before_snapshot TEXT NULL,
    ADD COLUMN after_snapshot TEXT NULL;

ALTER TABLE admin_audit_logs
    ADD CONSTRAINT fk_admin_audit_logs_organization
        FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE SET NULL;

CREATE INDEX idx_audit_logs_org_created
    ON admin_audit_logs (organization_id, created_at);

CREATE INDEX idx_audit_logs_org_action_created
    ON admin_audit_logs (organization_id, action, created_at);

CREATE INDEX idx_audit_logs_org_target
    ON admin_audit_logs (organization_id, target_type, target_id);
