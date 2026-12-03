CREATE TABLE roles (
    id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(60) NOT NULL,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(255) NULL,
    scope VARCHAR(20) NOT NULL,
    org_type VARCHAR(30) NULL,
    organization_id BIGINT NULL,
    is_system_protected BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_roles_scope_org_code UNIQUE (scope, organization_id, code),
    CONSTRAINT fk_roles_organization FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_roles_scope_org_type
    ON roles (scope, org_type, status);

CREATE TABLE permissions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(80) NOT NULL,
    name VARCHAR(120) NOT NULL,
    module_group VARCHAR(40) NOT NULL,
    scope VARCHAR(20) NOT NULL,
    description VARCHAR(255) NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_permissions_code UNIQUE (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_permissions_group_scope
    ON permissions (module_group, scope);

CREATE TABLE role_permissions (
    role_id BIGINT NOT NULL,
    permission_id BIGINT NOT NULL,
    PRIMARY KEY (role_id, permission_id),
    CONSTRAINT fk_rp_role FOREIGN KEY (role_id) REFERENCES roles (id) ON DELETE CASCADE,
    CONSTRAINT fk_rp_permission FOREIGN KEY (permission_id) REFERENCES permissions (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE organization_member_roles (
    id BIGINT NOT NULL AUTO_INCREMENT,
    member_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    assigned_by BIGINT NULL,
    assigned_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_omr_member_role UNIQUE (member_id, role_id),
    CONSTRAINT fk_omr_member FOREIGN KEY (member_id) REFERENCES organization_members (id) ON DELETE CASCADE,
    CONSTRAINT fk_omr_role FOREIGN KEY (role_id) REFERENCES roles (id) ON DELETE RESTRICT,
    CONSTRAINT fk_omr_assigned_by FOREIGN KEY (assigned_by) REFERENCES users (id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_omr_role
    ON organization_member_roles (role_id);

-- Seed default Organization Roles (system-protected templates)
INSERT INTO roles (code, name, description, scope, org_type, organization_id, is_system_protected, status) VALUES
('HH_OWNER', 'Chủ hộ gia đình', 'Toàn quyền quản lý hộ gia đình, thành viên và thú cưng.', 'ORGANIZATION', 'HOUSEHOLD', NULL, TRUE, 'ACTIVE'),
('HH_MEMBER', 'Thành viên hộ gia đình', 'Tham gia chăm sóc thú cưng, ghi nhật ký, sức khỏe và chi phí trong hộ gia đình.', 'ORGANIZATION', 'HOUSEHOLD', NULL, TRUE, 'ACTIVE'),
('SHOP_OWNER', 'Chủ cửa hàng Pet Shop', 'Toàn quyền quản trị cửa hàng, nhân viên, vai trò, dịch vụ và lịch hẹn.', 'ORGANIZATION', 'PET_SHOP', NULL, TRUE, 'ACTIVE'),
('SHOP_MANAGER', 'Quản lý cửa hàng', 'Quản lý vận hành cửa hàng, nhân viên, ca làm, khách hàng và lịch hẹn.', 'ORGANIZATION', 'PET_SHOP', NULL, TRUE, 'ACTIVE'),
('SHOP_STAFF', 'Nhân viên chăm sóc', 'Xem lịch hẹn được phân công, thực hiện các bước chăm sóc, tải ảnh và ghi nhật ký.', 'ORGANIZATION', 'PET_SHOP', NULL, TRUE, 'ACTIVE'),
('SHOP_RECEPTIONIST', 'Lễ tân cửa hàng', 'Tiếp nhận khách hàng, quản lý hồ sơ thú cưng đến làm dịch vụ và đặt lịch hẹn.', 'ORGANIZATION', 'PET_SHOP', NULL, TRUE, 'ACTIVE');

-- Seed Permissions across all 12 module groups
INSERT INTO permissions (code, name, module_group, scope, description) VALUES
-- ORGANIZATION
('ORG_VIEW', 'Xem thông tin tổ chức', 'ORGANIZATION', 'ORGANIZATION', 'Xem hồ sơ và cấu hình cơ bản của tổ chức'),
('ORG_MANAGE', 'Quản lý tổ chức', 'ORGANIZATION', 'ORGANIZATION', 'Cập nhật thông tin, trạng thái và thiết lập tổ chức'),
-- MEMBER
('MEMBER_VIEW', 'Xem danh sách thành viên', 'MEMBER', 'ORGANIZATION', 'Xem thành viên đang hoạt động trong tổ chức'),
('MEMBER_MANAGE', 'Quản lý thành viên', 'MEMBER', 'ORGANIZATION', 'Mời, duyệt yêu cầu tham gia, gỡ thành viên trong tổ chức'),
-- ROLE
('ROLE_VIEW', 'Xem vai trò và quyền', 'ROLE', 'ORGANIZATION', 'Xem danh sách vai trò và quyền của tổ chức'),
('ROLE_MANAGE', 'Quản lý vai trò tổ chức', 'ROLE', 'ORGANIZATION', 'Tạo/sửa vai trò tùy chỉnh và gán quyền trong phạm vi tổ chức'),
('SYSTEM_ROLE_MANAGE', 'Quản lý vai trò toàn hệ thống', 'ROLE', 'SYSTEM', 'Chỉ dành cho System Admin quản trị vai trò toàn nền tảng'),
-- CUSTOMER
('CUSTOMER_VIEW', 'Xem khách hàng', 'CUSTOMER', 'ORGANIZATION', 'Tra cứu hồ sơ khách hàng của cửa hàng'),
('CUSTOMER_MANAGE', 'Quản lý khách hàng', 'CUSTOMER', 'ORGANIZATION', 'Tạo và cập nhật hồ sơ khách hàng của cửa hàng'),
-- PET
('PET_VIEW', 'Xem thú cưng', 'PET', 'ORGANIZATION', 'Xem danh sách và hồ sơ thú cưng thuộc phạm vi tổ chức'),
('PET_MANAGE', 'Quản lý thú cưng', 'PET', 'ORGANIZATION', 'Thêm, sửa và lưu trữ hồ sơ thú cưng'),
-- EMPLOYEE
('EMPLOYEE_VIEW', 'Xem nhân viên', 'EMPLOYEE', 'ORGANIZATION', 'Xem danh sách hồ sơ nhân viên cửa hàng'),
('EMPLOYEE_MANAGE', 'Quản lý nhân viên', 'EMPLOYEE', 'ORGANIZATION', 'Tạo, cập nhật và quản lý trạng thái nhân viên'),
-- SHIFT
('SHIFT_VIEW', 'Xem ca làm việc', 'SHIFT', 'ORGANIZATION', 'Xem lịch ca làm việc của nhân viên'),
('SHIFT_MANAGE', 'Quản lý ca làm việc', 'SHIFT', 'ORGANIZATION', 'Tạo ca làm và phân công lịch làm việc nhân viên'),
-- CATALOG
('CATALOG_VIEW', 'Xem danh mục dịch vụ', 'CATALOG', 'ORGANIZATION', 'Xem danh mục dịch vụ chăm sóc và các bước mặc định'),
('CATALOG_MANAGE', 'Quản lý danh mục dịch vụ', 'CATALOG', 'ORGANIZATION', 'Tùy chỉnh dịch vụ chăm sóc và thời lượng của cửa hàng'),
-- APPOINTMENT
('APPOINTMENT_VIEW_OWN', 'Xem lịch hẹn được phân công', 'APPOINTMENT', 'ORGANIZATION', 'Chỉ xem các lịch hẹn mà nhân viên được phân công'),
('APPOINTMENT_VIEW_ALL', 'Xem toàn bộ lịch hẹn', 'APPOINTMENT', 'ORGANIZATION', 'Xem toàn bộ lịch hẹn trong cửa hàng'),
('APPOINTMENT_MANAGE', 'Quản lý lịch hẹn', 'APPOINTMENT', 'ORGANIZATION', 'Tạo, điều phối nhân viên, cập nhật trạng thái và hủy lịch hẹn'),
-- EXECUTION
('EXECUTION_PERFORM', 'Thực hiện quy trình chăm sóc', 'EXECUTION', 'ORGANIZATION', 'Đánh dấu hoàn thành bước chăm sóc, thêm ghi chú và ảnh trước/sau'),
-- JOURNAL
('JOURNAL_VIEW', 'Xem nhật ký chăm sóc', 'JOURNAL', 'ORGANIZATION', 'Xem lịch sử chăm sóc và ảnh trước/sau dịch vụ'),
('JOURNAL_WRITE', 'Ghi nhật ký chăm sóc', 'JOURNAL', 'ORGANIZATION', 'Ghi nhận kết quả thực hiện chăm sóc thú cưng'),
-- AUDIT
('AUDIT_VIEW', 'Xem nhật ký hoạt động tổ chức', 'AUDIT', 'ORGANIZATION', 'Tra cứu nhật ký thay đổi trong phạm vi tổ chức');

-- Map HH_OWNER permissions
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r
JOIN permissions p ON p.code IN (
    'ORG_VIEW', 'ORG_MANAGE',
    'MEMBER_VIEW', 'MEMBER_MANAGE',
    'PET_VIEW', 'PET_MANAGE',
    'CATALOG_VIEW',
    'JOURNAL_VIEW', 'JOURNAL_WRITE',
    'AUDIT_VIEW'
)
WHERE r.code = 'HH_OWNER' AND r.organization_id IS NULL;

-- Map HH_MEMBER permissions
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r
JOIN permissions p ON p.code IN (
    'ORG_VIEW',
    'MEMBER_VIEW',
    'PET_VIEW', 'PET_MANAGE',
    'CATALOG_VIEW',
    'JOURNAL_VIEW', 'JOURNAL_WRITE'
)
WHERE r.code = 'HH_MEMBER' AND r.organization_id IS NULL;

-- Map SHOP_OWNER permissions (all ORGANIZATION-scope permissions, NEVER SYSTEM_ROLE_MANAGE)
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r
JOIN permissions p ON p.scope = 'ORGANIZATION'
WHERE r.code = 'SHOP_OWNER' AND r.organization_id IS NULL;

-- Map SHOP_MANAGER permissions
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r
JOIN permissions p ON p.code IN (
    'ORG_VIEW',
    'MEMBER_VIEW', 'MEMBER_MANAGE',
    'ROLE_VIEW',
    'CUSTOMER_VIEW', 'CUSTOMER_MANAGE',
    'PET_VIEW', 'PET_MANAGE',
    'EMPLOYEE_VIEW', 'EMPLOYEE_MANAGE',
    'SHIFT_VIEW', 'SHIFT_MANAGE',
    'CATALOG_VIEW', 'CATALOG_MANAGE',
    'APPOINTMENT_VIEW_ALL', 'APPOINTMENT_MANAGE',
    'EXECUTION_PERFORM',
    'JOURNAL_VIEW', 'JOURNAL_WRITE',
    'AUDIT_VIEW'
)
WHERE r.code = 'SHOP_MANAGER' AND r.organization_id IS NULL;

-- Map SHOP_STAFF permissions (least privilege: assigned appointments, execution, journal only)
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r
JOIN permissions p ON p.code IN (
    'ORG_VIEW',
    'PET_VIEW',
    'SHIFT_VIEW',
    'CATALOG_VIEW',
    'APPOINTMENT_VIEW_OWN',
    'EXECUTION_PERFORM',
    'JOURNAL_VIEW', 'JOURNAL_WRITE'
)
WHERE r.code = 'SHOP_STAFF' AND r.organization_id IS NULL;

-- Map SHOP_RECEPTIONIST permissions (front-desk: customers, pets, appointments, view shifts/catalog)
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r
JOIN permissions p ON p.code IN (
    'ORG_VIEW',
    'CUSTOMER_VIEW', 'CUSTOMER_MANAGE',
    'PET_VIEW', 'PET_MANAGE',
    'SHIFT_VIEW',
    'CATALOG_VIEW',
    'APPOINTMENT_VIEW_ALL', 'APPOINTMENT_MANAGE',
    'JOURNAL_VIEW'
)
WHERE r.code = 'SHOP_RECEPTIONIST' AND r.organization_id IS NULL;

-- Backfill organization_member_roles from existing organization_members.member_role
INSERT INTO organization_member_roles (member_id, role_id, assigned_at)
SELECT om.id, r.id, om.joined_at
FROM organization_members om
JOIN organizations o ON o.id = om.organization_id
JOIN roles r
    ON r.organization_id IS NULL
   AND r.scope = 'ORGANIZATION'
   AND r.code = CASE
        WHEN o.type = 'HOUSEHOLD' AND om.member_role = 'OWNER' THEN 'HH_OWNER'
        WHEN o.type = 'HOUSEHOLD' THEN 'HH_MEMBER'
        WHEN o.type = 'PET_SHOP' AND om.member_role = 'OWNER' THEN 'SHOP_OWNER'
        WHEN o.type = 'PET_SHOP' AND om.member_role = 'MANAGER' THEN 'SHOP_MANAGER'
        ELSE 'SHOP_STAFF'
    END
WHERE NOT EXISTS (
    SELECT 1 FROM organization_member_roles omr
    WHERE omr.member_id = om.id AND omr.role_id = r.id
);
