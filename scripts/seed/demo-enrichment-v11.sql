-- ============================================================================
-- PawCare Incremental Demo Data Enrichment (Up to Prompt 11 – Customer Management)
-- 100% Idempotent | Natural-Key Lookups Only | Zero Hardcoded Local IDs
-- Zero Passwords / Secrets | Zero DROP/TRUNCATE/DELETE | Zero Overwrites
-- Compatible with MySQL 8 (Local & Render/Aiven Production)
-- ============================================================================
SET NAMES utf8mb4;
SET time_zone = '+07:00';

START TRANSACTION;

-- ----------------------------------------------------------------------------
-- 1. Repair any organization_members missing default organization_member_roles
--    (e.g. newly created Households before syncFromHouseholdMember fix)
-- ----------------------------------------------------------------------------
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
    WHERE omr.member_id = om.id
);

-- ----------------------------------------------------------------------------
-- 2. Demo Pet Shop Organization (PS-PETSPA) reusing existing user ngochung195@gmail.com
-- ----------------------------------------------------------------------------
-- Upgrade earlier PS-DEMO01 name/code in place if already seeded
UPDATE organizations
SET code = 'PS-PETSPA',
    name = 'Pet Salon & Spa',
    updated_at = NOW()
WHERE code = 'PS-DEMO01'
  AND NOT EXISTS (SELECT 1 FROM (SELECT id FROM organizations WHERE code = 'PS-PETSPA') existing_ps);

INSERT INTO organizations (code, name, type, status, owner_user_id, phone, email, address, timezone, created_at, updated_at)
SELECT 'PS-PETSPA',
       'Pet Salon & Spa',
       'PET_SHOP',
       'ACTIVE',
       u.id,
       '02838889999',
       'salon@pawcare.vn',
       '88 Nguyễn Huệ, Quận 1, TP. Hồ Chí Minh',
       'Asia/Ho_Chi_Minh',
       NOW(),
       NOW()
FROM users u
WHERE u.email = 'ngochung195@gmail.com'
  AND NOT EXISTS (SELECT 1 FROM organizations o WHERE o.code = 'PS-PETSPA');

-- ----------------------------------------------------------------------------
-- 3. Pet Shop Memberships (Owner, Manager, Staff) reusing existing accounts
-- ----------------------------------------------------------------------------
-- 3a. Owner: ngochung195@gmail.com
INSERT INTO organization_members (organization_id, user_id, member_role, status, joined_at, created_at, updated_at)
SELECT o.id, u.id, 'OWNER', 'ACTIVE', NOW(), NOW(), NOW()
FROM organizations o
JOIN users u ON u.email = 'ngochung195@gmail.com'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (
      SELECT 1 FROM organization_members om WHERE om.organization_id = o.id AND om.user_id = u.id
  );

-- 3b. Manager: minhhuu2008@gmail.com
INSERT INTO organization_members (organization_id, user_id, member_role, status, joined_at, created_at, updated_at)
SELECT o.id, u.id, 'MANAGER', 'ACTIVE', NOW(), NOW(), NOW()
FROM organizations o
JOIN users u ON u.email = 'minhhuu2008@gmail.com'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (
      SELECT 1 FROM organization_members om WHERE om.organization_id = o.id AND om.user_id = u.id
  );

-- 3c. Staff: quochuy2006@gmail.com
INSERT INTO organization_members (organization_id, user_id, member_role, status, joined_at, created_at, updated_at)
SELECT o.id, u.id, 'STAFF', 'ACTIVE', NOW(), NOW(), NOW()
FROM organizations o
JOIN users u ON u.email = 'quochuy2006@gmail.com'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (
      SELECT 1 FROM organization_members om WHERE om.organization_id = o.id AND om.user_id = u.id
  );

-- Assign Dynamic RBAC roles for Pet Shop members (idempotent)
INSERT INTO organization_member_roles (member_id, role_id, assigned_at)
SELECT om.id, r.id, om.joined_at
FROM organization_members om
JOIN organizations o ON o.id = om.organization_id
JOIN roles r
    ON r.organization_id IS NULL
   AND r.scope = 'ORGANIZATION'
   AND r.code = CASE
        WHEN om.member_role = 'OWNER' THEN 'SHOP_OWNER'
        WHEN om.member_role = 'MANAGER' THEN 'SHOP_MANAGER'
        ELSE 'SHOP_STAFF'
    END
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (
      SELECT 1 FROM organization_member_roles omr
      WHERE omr.member_id = om.id AND omr.role_id = r.id
  );

-- ----------------------------------------------------------------------------
-- 4. Pet Shop Customers (10 realistic records: 2 linked Users, 8 independent)
--    Idempotent via natural key (organization_id, phone)
-- ----------------------------------------------------------------------------
INSERT INTO customers (organization_id, user_id, full_name, phone, email, address, notes, status, created_by, created_at, updated_at)
SELECT o.id, linked.id, 'Minh Hữu', '0903100001', 'minhhuu2008@gmail.com', '15 Lê Lợi, Quận 1, TP.HCM',
       'Khách hàng thân thiết đã xác minh tài khoản PawCare.', 'ACTIVE', owner_u.id, NOW(), NOW()
FROM organizations o
JOIN users owner_u ON owner_u.email = 'ngochung195@gmail.com'
LEFT JOIN users linked ON linked.email = 'minhhuu2008@gmail.com'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (SELECT 1 FROM customers c WHERE c.organization_id = o.id AND c.phone = '0903100001');

INSERT INTO customers (organization_id, user_id, full_name, phone, email, address, notes, status, created_by, created_at, updated_at)
SELECT o.id, linked.id, 'Quốc Huy', '0903100002', 'quochuy2006@gmail.com', '24 Võ Văn Tần, Quận 3, TP.HCM',
       'Khách hàng đã liên kết tài khoản, hay đặt lịch cắt tỉa cuối tuần.', 'ACTIVE', owner_u.id, NOW(), NOW()
FROM organizations o
JOIN users owner_u ON owner_u.email = 'ngochung195@gmail.com'
LEFT JOIN users linked ON linked.email = 'quochuy2006@gmail.com'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (SELECT 1 FROM customers c WHERE c.organization_id = o.id AND c.phone = '0903100002');

INSERT INTO customers (organization_id, user_id, full_name, phone, email, address, notes, status, created_by, created_at, updated_at)
SELECT o.id, NULL, 'Trần Ngọc Lan', '0909100003', 'ngoclan.tran@example.com', '102 Hai Bà Trưng, Quận 1, TP.HCM',
       'Nuôi 2 bé (Poodle & mèo ALN), ưa dùng sữa tắm dịu nhẹ.', 'ACTIVE', owner_u.id, NOW(), NOW()
FROM organizations o
JOIN users owner_u ON owner_u.email = 'ngochung195@gmail.com'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (SELECT 1 FROM customers c WHERE c.organization_id = o.id AND c.phone = '0909100003');

INSERT INTO customers (organization_id, user_id, full_name, phone, email, address, notes, status, created_by, created_at, updated_at)
SELECT o.id, NULL, 'Lê Hoàng Phúc', '0909100004', 'hoangphuc.le@example.com', '45 Nguyễn Đình Chiểu, Quận 3, TP.HCM',
       'Thường đặt lịch sáng thứ 7, cần gọi trước 30 phút.', 'ACTIVE', owner_u.id, NOW(), NOW()
FROM organizations o
JOIN users owner_u ON owner_u.email = 'ngochung195@gmail.com'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (SELECT 1 FROM customers c WHERE c.organization_id = o.id AND c.phone = '0909100004');

INSERT INTO customers (organization_id, user_id, full_name, phone, email, address, notes, status, created_by, created_at, updated_at)
SELECT o.id, NULL, 'Phạm Thảo Vy', '0909100005', 'thaovy.pham@example.com', '12 Phan Xích Long, Phú Nhuận, TP.HCM',
       'Bé mèo dễ giật mình tiếng máy sấy mạnh.', 'ACTIVE', owner_u.id, NOW(), NOW()
FROM organizations o
JOIN users owner_u ON owner_u.email = 'ngochung195@gmail.com'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (SELECT 1 FROM customers c WHERE c.organization_id = o.id AND c.phone = '0909100005');

INSERT INTO customers (organization_id, user_id, full_name, phone, email, address, notes, status, created_by, created_at, updated_at)
SELECT o.id, NULL, 'Võ Gia Bảo', '0909100006', NULL, '78 Điện Biên Phủ, Bình Thạnh, TP.HCM',
       'Khách vãng lai sử dụng dịch vụ tắm vệ sinh.', 'ACTIVE', owner_u.id, NOW(), NOW()
FROM organizations o
JOIN users owner_u ON owner_u.email = 'ngochung195@gmail.com'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (SELECT 1 FROM customers c WHERE c.organization_id = o.id AND c.phone = '0909100006');

INSERT INTO customers (organization_id, user_id, full_name, phone, email, address, notes, status, created_by, created_at, updated_at)
SELECT o.id, NULL, 'Đặng Mỹ Linh', '0909100007', 'mylinh.dang@example.com', '55 Thảo Điền, TP. Thủ Đức',
       'Yêu cầu chụp ảnh trước và sau khi cắt tỉa.', 'ACTIVE', owner_u.id, NOW(), NOW()
FROM organizations o
JOIN users owner_u ON owner_u.email = 'ngochung195@gmail.com'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (SELECT 1 FROM customers c WHERE c.organization_id = o.id AND c.phone = '0909100007');

INSERT INTO customers (organization_id, user_id, full_name, phone, email, address, notes, status, created_by, created_at, updated_at)
SELECT o.id, NULL, 'Bùi Tuấn Kiệt', '0909100008', NULL, '210 Cách Mạng Tháng 8, Quận 10, TP.HCM',
       'Đặt gói chăm sóc định kỳ hàng tháng.', 'ACTIVE', owner_u.id, NOW(), NOW()
FROM organizations o
JOIN users owner_u ON owner_u.email = 'ngochung195@gmail.com'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (SELECT 1 FROM customers c WHERE c.organization_id = o.id AND c.phone = '0909100008');

INSERT INTO customers (organization_id, user_id, full_name, phone, email, address, notes, status, created_by, created_at, updated_at)
SELECT o.id, NULL, 'Huỳnh Khánh An', '0909100009', 'khanhan.huynh@example.com', '19 Nguyễn Thị Thập, Quận 7, TP.HCM',
       'Ưu tiên khung giờ chiều 14h–17h.', 'ACTIVE', owner_u.id, NOW(), NOW()
FROM organizations o
JOIN users owner_u ON owner_u.email = 'ngochung195@gmail.com'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (SELECT 1 FROM customers c WHERE c.organization_id = o.id AND c.phone = '0909100009');

INSERT INTO customers (organization_id, user_id, full_name, phone, email, address, notes, status, created_by, created_at, updated_at)
SELECT o.id, NULL, 'Đỗ Thanh Tùng', '0909100010', 'thanhtung.do@example.com', '99 Cộng Hòa, Tân Bình, TP.HCM',
       'Khách hàng đã chuyển nơi ở, tạm ngừng hoạt động.', 'INACTIVE', owner_u.id, NOW(), NOW()
FROM organizations o
JOIN users owner_u ON owner_u.email = 'ngochung195@gmail.com'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (SELECT 1 FROM customers c WHERE c.organization_id = o.id AND c.phone = '0909100010');

-- ----------------------------------------------------------------------------
-- 5. Shop Pets linked to Customers (6 pets, household_id = NULL)
-- ----------------------------------------------------------------------------
INSERT INTO pets (household_id, organization_id, customer_id, name, species, breed, gender, weight_kg, coat_color, notes, status, created_at, updated_at)
SELECT NULL, o.id, c.id, 'Mochi', 'DOG', 'Toy Poodle', 'FEMALE', 3.80, 'Kem', 'Hiền lành, thích chải lông.', 'ACTIVE', NOW(), NOW()
FROM organizations o
JOIN customers c ON c.organization_id = o.id AND c.phone = '0909100003'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (SELECT 1 FROM pets p WHERE p.organization_id = o.id AND p.customer_id = c.id AND p.name = 'Mochi');

INSERT INTO pets (household_id, organization_id, customer_id, name, species, breed, gender, weight_kg, coat_color, notes, status, created_at, updated_at)
SELECT NULL, o.id, c.id, 'Kem', 'CAT', 'Anh lông ngắn', 'MALE', 4.50, 'Xám xanh', 'Cần cắt móng nhẹ nhàng.', 'ACTIVE', NOW(), NOW()
FROM organizations o
JOIN customers c ON c.organization_id = o.id AND c.phone = '0909100003'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (SELECT 1 FROM pets p WHERE p.organization_id = o.id AND p.customer_id = c.id AND p.name = 'Kem');

INSERT INTO pets (household_id, organization_id, customer_id, name, species, breed, gender, weight_kg, coat_color, notes, status, created_at, updated_at)
SELECT NULL, o.id, c.id, 'Cà Phê', 'DOG', 'Pembroke Welsh Corgi', 'MALE', 11.20, 'Vàng trắng', 'Rụng lông nhiều mùa nóng.', 'ACTIVE', NOW(), NOW()
FROM organizations o
JOIN customers c ON c.organization_id = o.id AND c.phone = '0909100004'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (SELECT 1 FROM pets p WHERE p.organization_id = o.id AND p.customer_id = c.id AND p.name = 'Cà Phê');

INSERT INTO pets (household_id, organization_id, customer_id, name, species, breed, gender, weight_kg, coat_color, notes, status, created_at, updated_at)
SELECT NULL, o.id, c.id, 'Bơ', 'DOG', 'Shiba Inu', 'FEMALE', 8.60, 'Vàng nâu', 'Hơi nhạy cảm khi vệ sinh tai.', 'ACTIVE', NOW(), NOW()
FROM organizations o
JOIN customers c ON c.organization_id = o.id AND c.phone = '0909100004'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (SELECT 1 FROM pets p WHERE p.organization_id = o.id AND p.customer_id = c.id AND p.name = 'Bơ');

INSERT INTO pets (household_id, organization_id, customer_id, name, species, breed, gender, weight_kg, coat_color, notes, status, created_at, updated_at)
SELECT NULL, o.id, c.id, 'Mây', 'CAT', 'Ragdoll', 'FEMALE', 4.10, 'Trắng xám', 'Lông dài, cần gỡ rối trước khi tắm.', 'ACTIVE', NOW(), NOW()
FROM organizations o
JOIN customers c ON c.organization_id = o.id AND c.phone = '0909100005'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (SELECT 1 FROM pets p WHERE p.organization_id = o.id AND p.customer_id = c.id AND p.name = 'Mây');

INSERT INTO pets (household_id, organization_id, customer_id, name, species, breed, gender, weight_kg, coat_color, notes, status, created_at, updated_at)
SELECT NULL, o.id, c.id, 'Sóc', 'RABBIT', 'Holland Lop', 'MALE', 1.60, 'Nâu trắng', 'Chải lông và cắt móng định kỳ.', 'ACTIVE', NOW(), NOW()
FROM organizations o
JOIN customers c ON c.organization_id = o.id AND c.phone = '0903100001'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (SELECT 1 FROM pets p WHERE p.organization_id = o.id AND p.customer_id = c.id AND p.name = 'Sóc');

-- ----------------------------------------------------------------------------
-- 6. Pet Shop Invite Codes (ACTIVE, EXPIRED, REVOKED) & Join Requests (PENDING, REJECTED)
-- ----------------------------------------------------------------------------
INSERT INTO org_invite_codes (organization_id, code, default_role_id, max_uses, used_count, expires_at, status, created_by, created_at)
SELECT o.id, 'PSDEMO26A1', r.id, 5, 0, DATE_ADD(NOW(), INTERVAL 30 DAY), 'ACTIVE', u.id, NOW()
FROM organizations o
JOIN roles r ON r.code = 'SHOP_STAFF' AND r.organization_id IS NULL
JOIN users u ON u.email = 'ngochung195@gmail.com'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (SELECT 1 FROM org_invite_codes ic WHERE ic.code = 'PSDEMO26A1');

INSERT INTO org_invite_codes (organization_id, code, default_role_id, max_uses, used_count, expires_at, status, created_by, created_at)
SELECT o.id, 'PSDEMO26E2', r.id, 3, 0, DATE_SUB(NOW(), INTERVAL 2 DAY), 'EXPIRED', u.id, DATE_SUB(NOW(), INTERVAL 10 DAY)
FROM organizations o
JOIN roles r ON r.code = 'SHOP_STAFF' AND r.organization_id IS NULL
JOIN users u ON u.email = 'ngochung195@gmail.com'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (SELECT 1 FROM org_invite_codes ic WHERE ic.code = 'PSDEMO26E2');

INSERT INTO org_invite_codes (organization_id, code, default_role_id, max_uses, used_count, expires_at, status, created_by, created_at)
SELECT o.id, 'PSDEMO26R3', r.id, 2, 0, DATE_ADD(NOW(), INTERVAL 14 DAY), 'REVOKED', u.id, DATE_SUB(NOW(), INTERVAL 1 DAY)
FROM organizations o
JOIN roles r ON r.code = 'SHOP_RECEPTIONIST' AND r.organization_id IS NULL
JOIN users u ON u.email = 'ngochung195@gmail.com'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (SELECT 1 FROM org_invite_codes ic WHERE ic.code = 'PSDEMO26R3');

-- Historical REJECTED join request for nguyenhai@gmail.com into PS-DEMO01
INSERT INTO org_join_requests (organization_id, invite_code_id, user_id, status, message, reviewed_by, reviewed_at, created_at)
SELECT o.id, ic.id, req_u.id, 'REJECTED',
       'Em gửi nhầm mã mời cũ, xin phép gửi lại sau.',
       rev_u.id, DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_SUB(NOW(), INTERVAL 2 DAY)
FROM organizations o
JOIN org_invite_codes ic ON ic.code = 'PSDEMO26A1' AND ic.organization_id = o.id
JOIN users req_u ON req_u.email = 'nguyenhai@gmail.com'
JOIN users rev_u ON rev_u.email = 'ngochung195@gmail.com'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (
      SELECT 1 FROM org_join_requests jr
      WHERE jr.organization_id = o.id AND jr.user_id = req_u.id AND jr.status = 'REJECTED'
  );

-- Active PENDING join request for nguyenhai@gmail.com into PS-DEMO01 (for testing approval badge & workflow)
INSERT INTO org_join_requests (organization_id, invite_code_id, user_id, status, message, reviewed_by, reviewed_at, created_at)
SELECT o.id, ic.id, req_u.id, 'PENDING',
       'Em là Nguyễn Hải, xin gia nhập đội ngũ chăm sóc thú cưng của PawCare Pet Salon.',
       NULL, NULL, NOW()
FROM organizations o
JOIN org_invite_codes ic ON ic.code = 'PSDEMO26A1' AND ic.organization_id = o.id
JOIN users req_u ON req_u.email = 'nguyenhai@gmail.com'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (
      SELECT 1 FROM org_join_requests jr
      WHERE jr.organization_id = o.id AND jr.user_id = req_u.id AND jr.status = 'PENDING'
  )
  AND NOT EXISTS (
      SELECT 1 FROM organization_members om
      WHERE om.organization_id = o.id AND om.user_id = req_u.id AND om.status = 'ACTIVE'
  );

COMMIT;
