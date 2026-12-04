package com.pawcare.organization;

import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.repository.AdminAuditLogRepository;
import com.pawcare.common.exception.AccessDeniedOrganizationException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrgOwnershipTransferViewDto;
import com.pawcare.organization.dto.OrganizationMemberDto;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.OrgOwnershipTransfer;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationMemberRole;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.entity.OwnershipTransferStatus;
import com.pawcare.organization.repository.OrgOwnershipTransferRepository;
import com.pawcare.organization.repository.OrganizationRepository;
import com.pawcare.organization.service.OrgInviteCodeService;
import com.pawcare.organization.service.OrganizationMemberService;
import com.pawcare.organization.service.OrganizationOwnershipService;
import com.pawcare.organization.service.OrganizationService;
import com.pawcare.rbac.entity.Permission;
import com.pawcare.rbac.entity.PermissionModuleGroup;
import com.pawcare.rbac.entity.Role;
import com.pawcare.rbac.entity.RoleScope;
import com.pawcare.rbac.entity.RoleStatus;
import com.pawcare.rbac.repository.PermissionRepository;
import com.pawcare.rbac.repository.RoleRepository;
import com.pawcare.rbac.service.PermissionCheckService;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.rbac.service.RbacRoleService;
import com.pawcare.security.ActiveOrganizationResolver;
import com.pawcare.security.CustomUserDetails;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class OrgOwnershipProtectionIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private OrganizationOwnershipService ownershipService;
    @Autowired
    private OrgOwnershipTransferRepository transferRepository;
    @Autowired
    private OrgInviteCodeService inviteCodeService;
    @Autowired
    private RbacRoleService rbacRoleService;
    @Autowired
    private PermissionCheckService permissionCheckService;
    @Autowired
    private OrganizationService organizationService;
    @Autowired
    private OrganizationMemberService organizationMemberService;
    @Autowired
    private OrganizationRepository organizationRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private PermissionRepository permissionRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private AdminAuditLogRepository auditLogRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User ownerUser;
    private User managerUser;
    private User staffUser;
    private User systemAdminUser;

    @BeforeEach
    void setUp() {
        ownerUser = createUser("own-owner@test.local", "Chủ Cửa Hàng", SystemRole.USER);
        managerUser = createUser("own-manager@test.local", "Quản Lý Cửa Hàng", SystemRole.USER);
        staffUser = createUser("own-staff@test.local", "Nhân Viên Cửa Hàng", SystemRole.USER);
        systemAdminUser = createUser("own-sysadmin@test.local", "System Admin", SystemRole.ADMIN);
    }

    @Test
    void v15MigrationEnforcesSinglePendingTransferPerOrg() throws Exception {
        DriverManagerDataSource ds = new DriverManagerDataSource(
                "jdbc:h2:mem:v15_ownership_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "sa",
                ""
        );
        JdbcTemplate jdbc = new JdbcTemplate(ds);

        jdbc.execute("CREATE TABLE users (id BIGINT AUTO_INCREMENT PRIMARY KEY, email VARCHAR(150) NOT NULL UNIQUE)");
        jdbc.execute("CREATE TABLE organizations (id BIGINT AUTO_INCREMENT PRIMARY KEY, code VARCHAR(50) NOT NULL UNIQUE)");

        String v15Sql = new ClassPathResource("db/migration/V15__create_org_ownership_transfers.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        for (String stmt : v15Sql.split(";")) {
            String trimmed = stmt.trim();
            if (!trimmed.isEmpty()) {
                jdbc.execute(trimmed);
            }
        }

        jdbc.update("INSERT INTO users (id, email) VALUES (1, 'a@test.local'), (2, 'b@test.local'), (3, 'c@test.local')");
        jdbc.update("INSERT INTO organizations (id, code) VALUES (10, 'PS-000001')");

        jdbc.update("""
                INSERT INTO org_ownership_transfers (organization_id, from_user_id, to_user_id, status, expires_at)
                VALUES (10, 1, 2, 'PENDING', CURRENT_TIMESTAMP)
                """);

        // Second PENDING transfer for the same organization MUST violate UNIQUE constraint
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO org_ownership_transfers (organization_id, from_user_id, to_user_id, status, expires_at)
                VALUES (10, 1, 3, 'PENDING', CURRENT_TIMESTAMP)
                """)).isInstanceOf(Exception.class);

        // After cancelling/rejecting first transfer, a new PENDING transfer succeeds
        jdbc.update("UPDATE org_ownership_transfers SET status = 'CANCELLED' WHERE organization_id = 10");
        jdbc.update("""
                INSERT INTO org_ownership_transfers (organization_id, from_user_id, to_user_id, status, expires_at)
                VALUES (10, 1, 3, 'PENDING', CURRENT_TIMESTAMP)
                """);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM org_ownership_transfers", Long.class)).isEqualTo(2L);
    }

    @Test
    void blocksOwnerRoleInInviteCodesCustomOrgManageRoleAndDirectRbacAssignment() {
        Permission pOrgManage = ensurePermission(PermissionMatrix.ORG_MANAGE, PermissionModuleGroup.ORGANIZATION);
        Permission pMemberManage = ensurePermission(PermissionMatrix.MEMBER_MANAGE, PermissionModuleGroup.MEMBER);
        Permission pPetView = ensurePermission(PermissionMatrix.PET_VIEW, PermissionModuleGroup.PET);

        Role shopOwnerRole = ensureTemplateRole(PermissionMatrix.ROLE_SHOP_OWNER, "Chủ cửa hàng", OrganizationType.PET_SHOP, Set.of(pOrgManage, pMemberManage, pPetView));
        Role shopStaffRole = ensureTemplateRole(PermissionMatrix.ROLE_SHOP_STAFF, "Nhân viên", OrganizationType.PET_SHOP, Set.of(pPetView));

        OrganizationSummaryDto shop = createShop(ownerUser.getId(), "Shop Bảo Vệ Owner");
        OrganizationMemberDto staffMember = organizationMemberService.addMember(
                shop.id(), staffUser.getId(), OrganizationMemberRole.STAFF
        );

        Role customOwnerLikeRole = rbacRoleService.createOrganizationCustomRole(
                shop.id(), "CO_OWNER_CUSTOM", "Đồng sở hữu", null, List.of(PermissionMatrix.ORG_MANAGE, PermissionMatrix.PET_VIEW)
        );

        // 1. Even Owner CANNOT create an invite code with SHOP_OWNER
        assertThatThrownBy(() -> inviteCodeService.createInviteCode(
                ownerUser.getId(), shop.id(), shopOwnerRole.getId(), 5, null))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Chủ sở hữu");

        // 2. Even Owner CANNOT create an invite code with a custom role that has ORG_MANAGE
        assertThatThrownBy(() -> inviteCodeService.createInviteCode(
                ownerUser.getId(), shop.id(), customOwnerLikeRole.getId(), 5, null))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Chủ sở hữu");

        // 3. listAssignableRoles excludes SHOP_OWNER and customOwnerLikeRole, keeps SHOP_STAFF
        List<Role> assignable = inviteCodeService.listAssignableRoles(ownerUser.getId(), shop.id());
        assertThat(assignable).extracting(Role::getCode)
                .contains(PermissionMatrix.ROLE_SHOP_STAFF)
                .doesNotContain(PermissionMatrix.ROLE_SHOP_OWNER, "CO_OWNER_CUSTOM");

        // 4. Direct RBAC assignment of SHOP_OWNER is strictly blocked
        assertThatThrownBy(() -> rbacRoleService.assignRoleToMember(
                staffMember.id(), shopOwnerRole.getId(), ownerUser.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Chuyển quyền sở hữu");
    }

    @Test
    void fullTwoStepOwnershipTransferFlowUpdatesOwnerDemotesOldOwnerSyncsRbacAndEnforcesSecurity() throws Exception {
        Permission pOrgManage = ensurePermission(PermissionMatrix.ORG_MANAGE, PermissionModuleGroup.ORGANIZATION);
        Permission pOrgView = ensurePermission(PermissionMatrix.ORG_VIEW, PermissionModuleGroup.ORGANIZATION);
        Permission pMemberManage = ensurePermission(PermissionMatrix.MEMBER_MANAGE, PermissionModuleGroup.MEMBER);
        ensureTemplateRole(PermissionMatrix.ROLE_SHOP_OWNER, "Chủ cửa hàng", OrganizationType.PET_SHOP, Set.of(pOrgManage, pOrgView, pMemberManage));
        ensureTemplateRole(PermissionMatrix.ROLE_SHOP_MANAGER, "Quản lý cửa hàng", OrganizationType.PET_SHOP, Set.of(pOrgView, pMemberManage));

        OrganizationSummaryDto shop = createShop(ownerUser.getId(), "Shop Chuyển Quyền");
        organizationMemberService.addMember(shop.id(), managerUser.getId(), OrganizationMemberRole.MANAGER);
        organizationMemberService.addMember(shop.id(), staffUser.getId(), OrganizationMemberRole.STAFF);

        // Non-owner Manager receives 403; System ADMIN non-member cannot access shop ownership (redirected/blocked)
        mockMvc.perform(get("/workspace/ownership")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shop.id())
                        .with(user(new CustomUserDetails(managerUser))))
                .andExpect(status().isForbidden());

        // Even if System ADMIN joins shop as STAFF, System ADMIN still does NOT become Owner -> 403
        organizationMemberService.addMember(shop.id(), systemAdminUser.getId(), OrganizationMemberRole.STAFF);
        mockMvc.perform(get("/workspace/ownership")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shop.id())
                        .with(user(new CustomUserDetails(systemAdminUser))))
                .andExpect(status().isForbidden());

        // Owner initiates transfer to managerUser via POST
        mockMvc.perform(post("/workspace/ownership/transfer")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shop.id())
                        .with(csrf())
                        .with(user(new CustomUserDetails(ownerUser)))
                        .param("targetUserId", String.valueOf(managerUser.getId()))
                        .param("note", "Bàn giao quyền điều hành cửa hàng"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/workspace/ownership"));

        List<OrgOwnershipTransferViewDto> transfers = ownershipService.listOrganizationTransfers(ownerUser.getId(), shop.id());
        assertThat(transfers).hasSize(1);
        Long transferId = transfers.get(0).id();
        assertThat(transfers.get(0).effectiveStatus()).isEqualTo(OwnershipTransferStatus.PENDING);

        // Wrong user (staffUser) attempting to accept receives 403
        mockMvc.perform(post("/workspaces/ownership-transfers/" + transferId + "/accept")
                        .with(csrf())
                        .with(user(new CustomUserDetails(staffUser))))
                .andExpect(status().isForbidden());

        // Recipient (managerUser) sees pending ownership transfer on /invitations
        mockMvc.perform(get("/invitations")
                        .with(user(new CustomUserDetails(managerUser))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Yêu cầu tiếp nhận quyền sở hữu")))
                .andExpect(content().string(containsString("Shop Chuyển Quyền")));

        // Recipient accepts transfer -> atomic swap
        mockMvc.perform(post("/workspaces/ownership-transfers/" + transferId + "/accept")
                        .with(csrf())
                        .with(user(new CustomUserDetails(managerUser))))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/shop/dashboard"));

        // Verify canonical owner swapped, old owner demoted to MANAGER, new owner promoted to OWNER
        Organization updatedOrg = organizationRepository.findById(shop.id()).orElseThrow();
        assertThat(updatedOrg.getOwner().getId()).isEqualTo(managerUser.getId());
        assertThat(organizationMemberService.findMember(shop.id(), managerUser.getId()).orElseThrow().memberRole())
                .isEqualTo(OrganizationMemberRole.OWNER);
        assertThat(organizationMemberService.findMember(shop.id(), ownerUser.getId()).orElseThrow().memberRole())
                .isEqualTo(OrganizationMemberRole.MANAGER);

        // Dynamic RBAC permissions updated immediately
        assertThat(permissionCheckService.hasPermission(managerUser.getId(), shop.id(), PermissionMatrix.ORG_MANAGE)).isTrue();
        assertThat(permissionCheckService.hasPermission(ownerUser.getId(), shop.id(), PermissionMatrix.ORG_MANAGE)).isFalse();
        assertThat(permissionCheckService.getMemberRoles(ownerUser.getId(), shop.id()))
                .contains(PermissionMatrix.ROLE_SHOP_MANAGER)
                .doesNotContain(PermissionMatrix.ROLE_SHOP_OWNER);

        // Audit logs written for both REQUESTED and COMPLETED
        assertThat(auditLogRepository.findAll())
                .anyMatch(l -> l.getAction() == AuditAction.OWNERSHIP_TRANSFER_REQUESTED && transferId.equals(l.getTargetId()));
        assertThat(auditLogRepository.findAll())
                .anyMatch(l -> l.getAction() == AuditAction.OWNERSHIP_TRANSFER_COMPLETED && transferId.equals(l.getTargetId()));
    }

    @Test
    void handlesRejectCancelAndExpiredOwnershipTransfersCleanly() {
        OrganizationSummaryDto shop = createShop(ownerUser.getId(), "Shop Từ Chối & Hết Hạn");
        organizationMemberService.addMember(shop.id(), managerUser.getId(), OrganizationMemberRole.MANAGER);

        // 1. Recipient rejects -> ownership unchanged + audit log
        OrgOwnershipTransferViewDto t1 = ownershipService.initiateTransfer(
                ownerUser.getId(), shop.id(), managerUser.getId(), "Lần 1"
        );
        OrgOwnershipTransferViewDto rejected = ownershipService.rejectTransfer(managerUser.getId(), t1.id());
        assertThat(rejected.effectiveStatus()).isEqualTo(OwnershipTransferStatus.REJECTED);
        assertThat(organizationRepository.findById(shop.id()).orElseThrow().getOwner().getId())
                .isEqualTo(ownerUser.getId());

        // 2. Owner cancels pending transfer -> status CANCELLED
        OrgOwnershipTransferViewDto t2 = ownershipService.initiateTransfer(
                ownerUser.getId(), shop.id(), managerUser.getId(), "Lần 2"
        );
        OrgOwnershipTransferViewDto cancelled = ownershipService.cancelTransfer(ownerUser.getId(), shop.id(), t2.id());
        assertThat(cancelled.effectiveStatus()).isEqualTo(OwnershipTransferStatus.CANCELLED);

        // 3. Expired transfer cannot be accepted -> auto-marked EXPIRED and owner can create a new one
        OrgOwnershipTransferViewDto t3 = ownershipService.initiateTransfer(
                ownerUser.getId(), shop.id(), managerUser.getId(), "Lần 3"
        );
        OrgOwnershipTransfer t3Entity = transferRepository.findById(t3.id()).orElseThrow();
        t3Entity.setExpiresAt(Instant.now().minus(1, ChronoUnit.HOURS));
        transferRepository.saveAndFlush(t3Entity);

        assertThatThrownBy(() -> ownershipService.acceptTransfer(managerUser.getId(), t3.id()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("quá thời hạn");

        assertThat(transferRepository.findById(t3.id()).orElseThrow().getStatus())
                .isEqualTo(OwnershipTransferStatus.EXPIRED);

        // System ADMIN cannot initiate transfer even on active org
        assertThatThrownBy(() -> ownershipService.initiateTransfer(
                systemAdminUser.getId(), shop.id(), managerUser.getId(), "Admin bypass"))
                .isInstanceOf(AccessDeniedOrganizationException.class);
    }

    private OrganizationSummaryDto createShop(Long ownerId, String name) {
        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName(name);
        req.setType(OrganizationType.PET_SHOP);
        return organizationService.createOrganization(ownerId, req);
    }

    private Permission ensurePermission(String code, PermissionModuleGroup group) {
        return permissionRepository.findByCodeIgnoreCase(code).orElseGet(() -> {
            Permission p = new Permission();
            p.setCode(code);
            p.setName(code);
            p.setModuleGroup(group);
            p.setScope(RoleScope.ORGANIZATION);
            return permissionRepository.save(p);
        });
    }

    private Role ensureTemplateRole(String code, String name, OrganizationType orgType, Set<Permission> perms) {
        return roleRepository.findByCodeIgnoreCaseAndOrganizationIsNullAndScope(code, RoleScope.ORGANIZATION)
                .orElseGet(() -> {
                    Role r = new Role();
                    r.setCode(code);
                    r.setName(name);
                    r.setScope(RoleScope.ORGANIZATION);
                    r.setOrgType(orgType);
                    r.setOrganization(null);
                    r.setSystemProtected(true);
                    r.setStatus(RoleStatus.ACTIVE);
                    r.setPermissions(perms);
                    return roleRepository.save(r);
                });
    }

    private User createUser(String email, String fullName, SystemRole role) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Password123!"));
        u.setFullName(fullName);
        u.setRole(role);
        u.setStatus(UserStatus.ACTIVE);
        return userRepository.save(u);
    }
}
