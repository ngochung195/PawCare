-- ============================================================================
-- PawCare Incremental Seed Data – Prompt 12: Pet Ownership & Ownership History
-- 100% Idempotent | Natural-Key Lookups Only | Zero Hardcoded Local IDs
-- Inherits Users, Organizations (PS-PETSPA), Households, Customers, Pets from v11
-- ============================================================================
SET NAMES utf8mb4;
SET time_zone = '+07:00';

START TRANSACTION;

-- ----------------------------------------------------------------------------
-- 1. Ensure all existing HOUSEHOLD & CUSTOMER pets have active primary ownership
-- ----------------------------------------------------------------------------
INSERT INTO pet_ownerships (pet_id, owner_type, household_id, customer_id, organization_id, is_primary, start_at, end_at, created_at)
SELECT p.id, 'HOUSEHOLD', p.household_id, NULL, NULL, TRUE, p.created_at, NULL, p.created_at
FROM pets p
WHERE p.household_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM pet_ownerships po
      WHERE po.pet_id = p.id AND po.is_primary = TRUE AND po.end_at IS NULL
  );

INSERT INTO pet_ownerships (pet_id, owner_type, household_id, customer_id, organization_id, is_primary, start_at, end_at, created_at)
SELECT p.id, 'CUSTOMER', NULL, p.customer_id, NULL, TRUE, p.created_at, NULL, p.created_at
FROM pets p
WHERE p.household_id IS NULL
  AND p.customer_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM pet_ownerships po
      WHERE po.pet_id = p.id AND po.is_primary = TRUE AND po.end_at IS NULL
  );

-- ----------------------------------------------------------------------------
-- 2. Organization-owned Pet for PS-PETSPA ('Bánh Mì' – owner_type = ORGANIZATION)
-- ----------------------------------------------------------------------------
INSERT INTO pets (household_id, organization_id, customer_id, name, species, breed, gender, weight_kg, coat_color, notes, status, created_at, updated_at)
SELECT NULL, o.id, NULL, 'Bánh Mì', 'DOG', 'Golden Retriever', 'MALE', 24.50, 'Vàng mật ong',
       'Thú cưng đại diện tại cửa hàng Pet Salon & Spa (thuộc quyền sở hữu Organization).', 'ACTIVE', NOW(), NOW()
FROM organizations o
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (
      SELECT 1 FROM pets p
      WHERE p.organization_id = o.id AND p.household_id IS NULL AND p.customer_id IS NULL AND p.name = 'Bánh Mì'
  );

INSERT INTO pet_ownerships (pet_id, owner_type, household_id, customer_id, organization_id, is_primary, start_at, end_at, created_at)
SELECT p.id, 'ORGANIZATION', NULL, NULL, o.id, TRUE, p.created_at, NULL, p.created_at
FROM pets p
JOIN organizations o ON o.id = p.organization_id AND o.code = 'PS-PETSPA'
WHERE p.household_id IS NULL
  AND p.customer_id IS NULL
  AND p.name = 'Bánh Mì'
  AND NOT EXISTS (
      SELECT 1 FROM pet_ownerships po
      WHERE po.pet_id = p.id AND po.is_primary = TRUE AND po.end_at IS NULL
  );

-- ----------------------------------------------------------------------------
-- 3. Pet with Ownership Transfer History ('Sữa': ORGANIZATION PS-PETSPA -> CUSTOMER Đặng Mỹ Linh)
-- ----------------------------------------------------------------------------
INSERT INTO pets (household_id, organization_id, customer_id, name, species, breed, gender, weight_kg, coat_color, notes, status, created_at, updated_at)
SELECT NULL, o.id, c.id, 'Sữa', 'CAT', 'Munchkin', 'FEMALE', 3.10, 'Trắng kem',
       'Thú cưng được nhận nuôi từ Pet Salon & Spa sang khách hàng Đặng Mỹ Linh (có lịch sử đổi chủ).', 'ACTIVE',
       DATE_SUB(NOW(), INTERVAL 15 DAY), NOW()
FROM organizations o
JOIN customers c ON c.organization_id = o.id AND c.phone = '0909100007'
WHERE o.code = 'PS-PETSPA'
  AND NOT EXISTS (
      SELECT 1 FROM pets p
      WHERE p.organization_id = o.id AND p.customer_id = c.id AND p.name = 'Sữa'
  );

-- Historical closed ownership (ORGANIZATION PS-PETSPA, ended 5 days ago)
INSERT INTO pet_ownerships (pet_id, owner_type, household_id, customer_id, organization_id, is_primary, start_at, end_at, created_at)
SELECT p.id, 'ORGANIZATION', NULL, NULL, o.id, TRUE,
       DATE_SUB(NOW(), INTERVAL 15 DAY),
       DATE_SUB(NOW(), INTERVAL 5 DAY),
       DATE_SUB(NOW(), INTERVAL 15 DAY)
FROM pets p
JOIN organizations o ON o.id = p.organization_id AND o.code = 'PS-PETSPA'
JOIN customers c ON c.id = p.customer_id AND c.phone = '0909100007'
WHERE p.name = 'Sữa'
  AND NOT EXISTS (
      SELECT 1 FROM pet_ownerships po
      WHERE po.pet_id = p.id AND po.owner_type = 'ORGANIZATION' AND po.organization_id = o.id AND po.end_at IS NOT NULL
  );

-- Current active primary ownership (CUSTOMER Đặng Mỹ Linh, active since 5 days ago)
INSERT INTO pet_ownerships (pet_id, owner_type, household_id, customer_id, organization_id, is_primary, start_at, end_at, created_at)
SELECT p.id, 'CUSTOMER', NULL, c.id, NULL, TRUE,
       DATE_SUB(NOW(), INTERVAL 5 DAY),
       NULL,
       DATE_SUB(NOW(), INTERVAL 5 DAY)
FROM pets p
JOIN organizations o ON o.id = p.organization_id AND o.code = 'PS-PETSPA'
JOIN customers c ON c.id = p.customer_id AND c.phone = '0909100007'
WHERE p.name = 'Sữa'
  AND NOT EXISTS (
      SELECT 1 FROM pet_ownerships po
      WHERE po.pet_id = p.id AND po.is_primary = TRUE AND po.end_at IS NULL
  );

COMMIT;
