CREATE TABLE care_task_catalog (
    id BIGINT NOT NULL AUTO_INCREMENT,
    organization_id BIGINT NULL,
    parent_catalog_id BIGINT NULL,
    code VARCHAR(50) NOT NULL,
    name VARCHAR(150) NOT NULL,
    description VARCHAR(1000) NULL,
    default_duration_minutes INT NOT NULL,
    base_price DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    scope_key BIGINT GENERATED ALWAYS AS (COALESCE(organization_id, 0)),
    PRIMARY KEY (id),
    CONSTRAINT uk_catalog_scope_code UNIQUE (scope_key, code),
    CONSTRAINT chk_catalog_duration CHECK (default_duration_minutes > 0),
    CONSTRAINT chk_catalog_price CHECK (base_price >= 0),
    CONSTRAINT fk_catalog_organization FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE RESTRICT,
    CONSTRAINT fk_catalog_parent FOREIGN KEY (parent_catalog_id) REFERENCES care_task_catalog (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_catalog_org_status
    ON care_task_catalog (organization_id, status);

CREATE INDEX idx_catalog_parent
    ON care_task_catalog (parent_catalog_id);

-- Seed 7 canonical System Catalog services (organization_id = NULL, idempotent)
INSERT INTO care_task_catalog (organization_id, parent_catalog_id, code, name, description, default_duration_minutes, base_price, status)
SELECT NULL, NULL, 'SYS-BATH', 'Tắm', 'Tắm vệ sinh toàn thân bằng sữa tắm chuyên dụng dịu nhẹ cho thú cưng.', 45, 150000.00, 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM care_task_catalog WHERE organization_id IS NULL AND code = 'SYS-BATH');

INSERT INTO care_task_catalog (organization_id, parent_catalog_id, code, name, description, default_duration_minutes, base_price, status)
SELECT NULL, NULL, 'SYS-DRY', 'Sấy lông', 'Sấy khô và tạo độ bồng bềnh cho lông với nhiệt độ ấm an toàn.', 30, 80000.00, 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM care_task_catalog WHERE organization_id IS NULL AND code = 'SYS-DRY');

INSERT INTO care_task_catalog (organization_id, parent_catalog_id, code, name, description, default_duration_minutes, base_price, status)
SELECT NULL, NULL, 'SYS-GROOM', 'Cắt tỉa lông', 'Cắt tỉa tạo kiểu gọn gàng theo giống loài và yêu cầu của chủ thú cưng.', 60, 250000.00, 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM care_task_catalog WHERE organization_id IS NULL AND code = 'SYS-GROOM');

INSERT INTO care_task_catalog (organization_id, parent_catalog_id, code, name, description, default_duration_minutes, base_price, status)
SELECT NULL, NULL, 'SYS-EAR', 'Vệ sinh tai', 'Nhổ lông tai nhẹ nhàng và làm sạch ống tai bằng dung dịch chuyên dụng.', 15, 50000.00, 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM care_task_catalog WHERE organization_id IS NULL AND code = 'SYS-EAR');

INSERT INTO care_task_catalog (organization_id, parent_catalog_id, code, name, description, default_duration_minutes, base_price, status)
SELECT NULL, NULL, 'SYS-NAIL', 'Cắt móng', 'Cắt và mài tròn móng an toàn, tránh chạm mạch máu.', 15, 40000.00, 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM care_task_catalog WHERE organization_id IS NULL AND code = 'SYS-NAIL');

INSERT INTO care_task_catalog (organization_id, parent_catalog_id, code, name, description, default_duration_minutes, base_price, status)
SELECT NULL, NULL, 'SYS-BRUSH', 'Chải lông', 'Chải gỡ rối, loại bỏ lông rụng và kích thích tuần hoàn da.', 25, 70000.00, 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM care_task_catalog WHERE organization_id IS NULL AND code = 'SYS-BRUSH');

INSERT INTO care_task_catalog (organization_id, parent_catalog_id, code, name, description, default_duration_minutes, base_price, status)
SELECT NULL, NULL, 'SYS-DENTAL', 'Vệ sinh răng miệng', 'Đánh răng và làm sạch mảng bám giúp hơi thở thơm mát.', 20, 90000.00, 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM care_task_catalog WHERE organization_id IS NULL AND code = 'SYS-DENTAL');
