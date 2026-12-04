package com.pawcare.rbac;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrganizationMemberDto;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.OrganizationMemberRole;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.service.OrganizationMemberService;
import com.pawcare.organization.service.OrganizationService;
import com.pawcare.rbac.entity.OrganizationMemberRoleAssignment;
import com.pawcare.rbac.entity.Permission;
import com.pawcare.rbac.entity.PermissionModuleGroup;
import com.pawcare.rbac.entity.Role;
import com.pawcare.rbac.entity.RoleScope;
import com.pawcare.rbac.entity.RoleStatus;
import com.pawcare.rbac.repository.PermissionRepository;
import com.pawcare.rbac.repository.RoleRepository;
import com.pawcare.rbac.service.RbacRoleService;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class DynamicRbacIntegrationTest {

    @Autowired
    private RbacRoleService rbacRoleService;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private PermissionRepository permissionRepository;
    @Autowired
    private OrganizationService organizationService;
    @Autowired
    private OrganizationMemberService organizationMemberService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User ownerUser;
    private User staffUser;

    @BeforeEach
    void setUp() {
        ownerUser = createUser("rbac-owner@test.local", "Chủ Cửa Hàng", SystemRole.USER);
        staffUser = createUser("rbac-staff@test.local", "Nhân Viên Chăm Sóc", SystemRole.USER);
    }

    @Test
    void v12MigrationSeedsRolesPermissionsMappingsAndBackfillsMemberRoles() throws Exception {
        DriverManagerDataSource ds = new DriverManagerDataSource(
                "jdbc:h2:mem:v12_rbac_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "sa",
                ""
        );
        JdbcTemplate jdbc = new JdbcTemplate(ds);

        jdbc.execute("""
                CREATE TABLE users (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    email VARCHAR(150) NOT NULL UNIQUE
                )
                """);
        jdbc.execute("""
                CREATE TABLE organizations (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    code VARCHAR(50) NOT NULL UNIQUE,
                    name VARCHAR(150) NOT NULL,
                    type VARCHAR(30) NOT NULL,
                    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE'
                )
                """);
        jdbc.execute("""
                CREATE TABLE organization_members (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    organization_id BIGINT NOT NULL,
                    user_id BIGINT NOT NULL,
                    member_role VARCHAR(30) NOT NULL,
                    status VARCHAR(20) NOT NULL,
                    joined_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);

        jdbc.update("INSERT INTO users (id, email) VALUES (1, 'u1@test.local'), (2, 'u2@test.local'), (3, 'u3@test.local'), (4, 'u4@test.local')");
        jdbc.update("INSERT INTO organizations (id, code, name, type, status) VALUES (10, 'HH-000001', 'Gia Đình A', 'HOUSEHOLD', 'ACTIVE')");
        jdbc.update("INSERT INTO organizations (id, code, name, type, status) VALUES (20, 'PS-000001', 'Paw Spa', 'PET_SHOP', 'ACTIVE')");
        jdbc.update("INSERT INTO organization_members (id, organization_id, user_id, member_role, status) VALUES (101, 10, 1, 'OWNER', 'ACTIVE')");
        jdbc.update("INSERT INTO organization_members (id, organization_id, user_id, member_role, status) VALUES (102, 10, 2, 'MEMBER', 'ACTIVE')");
        jdbc.update("INSERT INTO organization_members (id, organization_id, user_id, member_role, status) VALUES (201, 20, 1, 'OWNER', 'ACTIVE')");
        jdbc.update("INSERT INTO organization_members (id, organization_id, user_id, member_role, status) VALUES (202, 20, 3, 'MANAGER', 'ACTIVE')");
        jdbc.update("INSERT INTO organization_members (id, organization_id, user_id, member_role, status) VALUES (203, 20, 4, 'STAFF', 'ACTIVE')");

        String v12Sql = new ClassPathResource("db/migration/V12__create_dynamic_rbac_tables_and_seed.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        for (String stmt : v12Sql.split(";")) {
            String trimmed = stmt.trim();
            if (!trimmed.isEmpty()) {
                jdbc.execute(trimmed);
            }
        }

        // 1. Verify all 6 default Organization Roles seeded and system-protected
        List<Map<String, Object>> seededRoles = jdbc.queryForList(
                "SELECT code, scope, org_type, organization_id, is_system_protected, status FROM roles ORDER BY code"
        );
        assertThat(seededRoles).hasSize(6);
        assertThat(seededRoles)
                .extracting(r -> (String) r.get("code"))
                .containsExactlyInAnyOrder(
                        "HH_OWNER", "HH_MEMBER",
                        "SHOP_OWNER", "SHOP_MANAGER", "SHOP_STAFF", "SHOP_RECEPTIONIST"
                );
        assertThat(seededRoles).allSatisfy(r -> {
            assertThat(r.get("scope")).isEqualTo("ORGANIZATION");
            assertThat(r.get("organization_id")).isNull();
            assertThat(r.get("is_system_protected")).isEqualTo(Boolean.TRUE);
            assertThat(r.get("status")).isEqualTo("ACTIVE");
        });

        // 2. Verify all 12 Permission module groups seeded
        List<String> groups = jdbc.queryForList("SELECT DISTINCT module_group FROM permissions", String.class);
        assertThat(groups).containsExactlyInAnyOrder(
                "ORGANIZATION", "MEMBER", "ROLE", "CUSTOMER", "PET", "EMPLOYEE",
                "SHIFT", "CATALOG", "APPOINTMENT", "EXECUTION", "JOURNAL", "AUDIT"
        );

        // 3. Verify least privilege for SHOP_STAFF and no SYSTEM permissions on any Organization role
        List<String> staffPerms = jdbc.queryForList("""
                SELECT p.code
                FROM role_permissions rp
                JOIN roles r ON r.id = rp.role_id
                JOIN permissions p ON p.id = rp.permission_id
                WHERE r.code = 'SHOP_STAFF'
                """, String.class);
        assertThat(staffPerms).contains("APPOINTMENT_VIEW_OWN", "EXECUTION_PERFORM", "JOURNAL_WRITE");
        assertThat(staffPerms).doesNotContain(
                "ROLE_MANAGE", "MEMBER_MANAGE", "ORG_MANAGE",
                "SYSTEM_ROLE_MANAGE", "APPOINTMENT_VIEW_ALL", "EMPLOYEE_MANAGE"
        );

        List<String> shopOwnerPerms = jdbc.queryForList("""
                SELECT p.code
                FROM role_permissions rp
                JOIN roles r ON r.id = rp.role_id
                JOIN permissions p ON p.id = rp.permission_id
                WHERE r.code = 'SHOP_OWNER'
                """, String.class);
        assertThat(shopOwnerPerms).contains("ORG_MANAGE", "ROLE_MANAGE", "MEMBER_MANAGE", "APPOINTMENT_MANAGE");
        assertThat(shopOwnerPerms).doesNotContain("SYSTEM_ROLE_MANAGE");

        Long systemPermsOnOrgRoles = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM role_permissions rp
                JOIN roles r ON r.id = rp.role_id
                JOIN permissions p ON p.id = rp.permission_id
                WHERE r.scope = 'ORGANIZATION' AND p.scope = 'SYSTEM'
                """, Long.class);
        assertThat(systemPermsOnOrgRoles).isZero();

        // 4. Verify backfill organization_member_roles matches existing organization_members
        Map<Long, String> backfilled = jdbc.queryForList("""
                SELECT omr.member_id, r.code
                FROM organization_member_roles omr
                JOIN roles r ON r.id = omr.role_id
                """).stream().collect(Collectors.toMap(
                row -> ((Number) row.get("member_id")).longValue(),
                row -> (String) row.get("code")
        ));
        assertThat(backfilled).containsExactlyInAnyOrderEntriesOf(Map.of(
                101L, "HH_OWNER",
                102L, "HH_MEMBER",
                201L, "SHOP_OWNER",
                202L, "SHOP_MANAGER",
                203L, "SHOP_STAFF"
        ));
    }

    @Test
    void preventsDuplicateRoleCodeAndBlocksSystemPermissionOnOrgRole() {
        seedPermission("PET_VIEW", PermissionModuleGroup.PET, RoleScope.ORGANIZATION);
        seedPermission("EXECUTION_PERFORM", PermissionModuleGroup.EXECUTION, RoleScope.ORGANIZATION);
        seedPermission("SYSTEM_ROLE_MANAGE", PermissionModuleGroup.ROLE, RoleScope.SYSTEM);

        seedTemplateRole("SHOP_STAFF", OrganizationType.PET_SHOP);

        OrganizationSummaryDto shopA = createOrg(ownerUser.getId(), "Shop Alpha", OrganizationType.PET_SHOP);
        OrganizationSummaryDto shopB = createOrg(ownerUser.getId(), "Shop Beta", OrganizationType.PET_SHOP);

        // Create custom role in shopA
        Role seniorGroomer = rbacRoleService.createOrganizationCustomRole(
                shopA.id(),
                "senior_groomer",
                "Thợ cắt tỉa cao cấp",
                "Chuyên cắt tỉa tạo kiểu",
                List.of("PET_VIEW", "EXECUTION_PERFORM")
        );
        assertThat(seniorGroomer.getCode()).isEqualTo("SENIOR_GROOMER");
        assertThat(seniorGroomer.getScope()).isEqualTo(RoleScope.ORGANIZATION);
        assertThat(seniorGroomer.getOrgType()).isEqualTo(OrganizationType.PET_SHOP);
        assertThat(seniorGroomer.isSystemProtected()).isFalse();

        // Duplicate code (case-insensitive) in same organization is rejected
        assertThatThrownBy(() -> rbacRoleService.createOrganizationCustomRole(
                shopA.id(), "SENIOR_GROOMER", "Trùng mã", null, List.of("PET_VIEW")))
                .isInstanceOf(BusinessRuleException.class);

        // Colliding with default template role code is rejected
        assertThatThrownBy(() -> rbacRoleService.createOrganizationCustomRole(
                shopA.id(), "shop_staff", "Trùng mẫu", null, List.of("PET_VIEW")))
                .isInstanceOf(BusinessRuleException.class);

        // Same custom role code in a DIFFERENT organization is allowed
        Role shopBGroomer = rbacRoleService.createOrganizationCustomRole(
                shopB.id(), "SENIOR_GROOMER", "Thợ cắt tỉa Beta", null, List.of("PET_VIEW")
        );
        assertThat(shopBGroomer.getId()).isNotEqualTo(seniorGroomer.getId());

        // Assigning a SYSTEM-scope permission to an Organization role is rejected
        assertThatThrownBy(() -> rbacRoleService.createOrganizationCustomRole(
                shopA.id(), "BAD_ADMIN_ROLE", "Quyền hệ thống", null, List.of("PET_VIEW", "SYSTEM_ROLE_MANAGE")))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void enforcesRoleAssignmentBoundariesNoSystemRoleNoCrossOrgNoWrongOrgType() {
        Permission petView = seedPermission("PET_VIEW", PermissionModuleGroup.PET, RoleScope.ORGANIZATION);
        Permission execPerform = seedPermission("EXECUTION_PERFORM", PermissionModuleGroup.EXECUTION, RoleScope.ORGANIZATION);

        Role shopManagerTemplate = seedTemplateRole("SHOP_MANAGER", OrganizationType.PET_SHOP, Set.of(petView));
        Role systemAdminRole = new Role();
        systemAdminRole.setCode("SYS_SUPER_ADMIN");
        systemAdminRole.setName("Quản trị toàn nền tảng");
        systemAdminRole.setScope(RoleScope.SYSTEM);
        systemAdminRole.setSystemProtected(true);
        systemAdminRole.setStatus(RoleStatus.ACTIVE);
        systemAdminRole = roleRepository.save(systemAdminRole);

        OrganizationSummaryDto householdOrg = createOrg(ownerUser.getId(), "Nhà Minh", OrganizationType.HOUSEHOLD);
        OrganizationSummaryDto shopA = createOrg(ownerUser.getId(), "Shop A", OrganizationType.PET_SHOP);
        OrganizationSummaryDto shopB = createOrg(ownerUser.getId(), "Shop B", OrganizationType.PET_SHOP);

        OrganizationMemberDto hhOwnerMember = organizationMemberService.findMember(householdOrg.id(), ownerUser.getId()).orElseThrow();
        OrganizationMemberDto shopAStaffMember = organizationMemberService.addMember(
                shopA.id(), staffUser.getId(), OrganizationMemberRole.STAFF
        );

        Role shopACustom = rbacRoleService.createOrganizationCustomRole(
                shopA.id(), "GROOMER_A", "Groomer A", null, List.of("EXECUTION_PERFORM")
        );
        Role shopBCustom = rbacRoleService.createOrganizationCustomRole(
                shopB.id(), "GROOMER_B", "Groomer B", null, List.of("PET_VIEW")
        );

        // 1. Valid multi-role assignment in shopA works & aggregates permissions
        OrganizationMemberRoleAssignment a1 = rbacRoleService.assignRoleToMember(shopAStaffMember.id(), shopManagerTemplate.getId(), ownerUser.getId());
        OrganizationMemberRoleAssignment a2 = rbacRoleService.assignRoleToMember(shopAStaffMember.id(), shopACustom.getId(), ownerUser.getId());
        assertThat(a1.getId()).isNotNull();
        assertThat(a2.getId()).isNotNull();
        assertThat(rbacRoleService.getEffectivePermissionCodes(shopAStaffMember.id()))
                .containsExactlyInAnyOrder("PET_VIEW", "EXECUTION_PERFORM");

        // Duplicate assignment of same role to same member is rejected
        assertThatThrownBy(() -> rbacRoleService.assignRoleToMember(shopAStaffMember.id(), shopACustom.getId(), ownerUser.getId()))
                .isInstanceOf(BusinessRuleException.class);

        // 2. Assigning a SYSTEM role via Organization is strictly rejected
        Long sysRoleId = systemAdminRole.getId();
        assertThatThrownBy(() -> rbacRoleService.assignRoleToMember(shopAStaffMember.id(), sysRoleId, ownerUser.getId()))
                .isInstanceOf(BusinessRuleException.class);

        // 3. Assigning shopB's custom role to shopA's member is rejected
        assertThatThrownBy(() -> rbacRoleService.assignRoleToMember(shopAStaffMember.id(), shopBCustom.getId(), ownerUser.getId()))
                .isInstanceOf(BusinessRuleException.class);

        // 4. Assigning PET_SHOP template role to HOUSEHOLD member is rejected
        assertThatThrownBy(() -> rbacRoleService.assignRoleToMember(hhOwnerMember.id(), shopManagerTemplate.getId(), ownerUser.getId()))
                .isInstanceOf(BusinessRuleException.class);

        // 5. SystemRole on User entity remains completely untouched
        assertThat(userRepository.findById(staffUser.getId()).orElseThrow().getRole()).isEqualTo(SystemRole.USER);
    }

    private Permission seedPermission(String code, PermissionModuleGroup group, RoleScope scope) {
        Permission p = new Permission();
        p.setCode(code);
        p.setName(code);
        p.setModuleGroup(group);
        p.setScope(scope);
        return permissionRepository.save(p);
    }

    private Role seedTemplateRole(String code, OrganizationType orgType) {
        return seedTemplateRole(code, orgType, Set.of());
    }

    private Role seedTemplateRole(String code, OrganizationType orgType, Set<Permission> permissions) {
        Role r = new Role();
        r.setCode(code);
        r.setName(code);
        r.setScope(RoleScope.ORGANIZATION);
        r.setOrgType(orgType);
        r.setOrganization(null);
        r.setSystemProtected(true);
        r.setStatus(RoleStatus.ACTIVE);
        r.setPermissions(permissions);
        return roleRepository.save(r);
    }

    private OrganizationSummaryDto createOrg(Long ownerId, String name, OrganizationType type) {
        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName(name);
        req.setType(type);
        return organizationService.createOrganization(ownerId, req);
    }

    private User createUser(String email, String fullName, SystemRole systemRole) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Password123!"));
        u.setFullName(fullName);
        u.setRole(systemRole);
        u.setStatus(UserStatus.ACTIVE);
        return userRepository.save(u);
    }
}
