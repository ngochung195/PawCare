package com.pawcare.organization;

import com.pawcare.common.exception.AccessDeniedOrganizationException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.InviteCodePublicPreviewDto;
import com.pawcare.organization.dto.OrgInviteCodeViewDto;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.InviteCodeStatus;
import com.pawcare.organization.entity.OrgInviteCode;
import com.pawcare.organization.entity.OrganizationMemberRole;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.repository.OrgInviteCodeRepository;
import com.pawcare.organization.service.OrgInviteCodeService;
import com.pawcare.organization.service.OrganizationMemberService;
import com.pawcare.organization.service.OrganizationService;
import com.pawcare.rbac.entity.Role;
import com.pawcare.rbac.entity.RoleScope;
import com.pawcare.rbac.entity.RoleStatus;
import com.pawcare.rbac.repository.RoleRepository;
import com.pawcare.rbac.service.PermissionMatrix;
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
class OrgInviteCodeIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private OrgInviteCodeService inviteCodeService;
    @Autowired
    private OrgInviteCodeRepository inviteCodeRepository;
    @Autowired
    private OrganizationService organizationService;
    @Autowired
    private OrganizationMemberService organizationMemberService;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User ownerUser;
    private User managerUser;
    private User staffUser;
    private User otherShopOwner;

    private Role shopOwnerRole;
    private Role shopStaffRole;
    private Role hhMemberRole;
    private Role systemAdminRole;

    @BeforeEach
    void setUp() {
        ownerUser = createUser("ic-owner@test.local", "Chủ Cửa Hàng");
        managerUser = createUser("ic-manager@test.local", "Quản Lý Shop");
        staffUser = createUser("ic-staff@test.local", "Nhân Viên Shop");
        otherShopOwner = createUser("ic-other@test.local", "Chủ Shop Khác");

        shopOwnerRole = seedTemplateRole(PermissionMatrix.ROLE_SHOP_OWNER, "Chủ cửa hàng", OrganizationType.PET_SHOP);
        shopStaffRole = seedTemplateRole(PermissionMatrix.ROLE_SHOP_STAFF, "Nhân viên chăm sóc", OrganizationType.PET_SHOP);
        hhMemberRole = seedTemplateRole(PermissionMatrix.ROLE_HH_MEMBER, "Thành viên hộ gia đình", OrganizationType.HOUSEHOLD);

        systemAdminRole = new Role();
        systemAdminRole.setCode("SYS_ADMIN_CODE_TEST");
        systemAdminRole.setName("Quản trị hệ thống");
        systemAdminRole.setScope(RoleScope.SYSTEM);
        systemAdminRole.setSystemProtected(true);
        systemAdminRole.setStatus(RoleStatus.ACTIVE);
        systemAdminRole = roleRepository.save(systemAdminRole);
    }

    @Test
    void v13MigrationCreatesOrgInviteCodesTableWithConstraints() throws Exception {
        DriverManagerDataSource ds = new DriverManagerDataSource(
                "jdbc:h2:mem:v13_invite_codes_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "sa",
                ""
        );
        JdbcTemplate jdbc = new JdbcTemplate(ds);

        jdbc.execute("CREATE TABLE users (id BIGINT AUTO_INCREMENT PRIMARY KEY, email VARCHAR(150) NOT NULL UNIQUE)");
        jdbc.execute("CREATE TABLE organizations (id BIGINT AUTO_INCREMENT PRIMARY KEY, code VARCHAR(50) NOT NULL UNIQUE, name VARCHAR(150) NOT NULL)");
        jdbc.execute("CREATE TABLE roles (id BIGINT AUTO_INCREMENT PRIMARY KEY, code VARCHAR(60) NOT NULL)");

        String v13Sql = new ClassPathResource("db/migration/V13__create_org_invite_codes.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        for (String stmt : v13Sql.split(";")) {
            String trimmed = stmt.trim();
            if (!trimmed.isEmpty()) {
                jdbc.execute(trimmed);
            }
        }

        jdbc.update("INSERT INTO users (id, email) VALUES (1, 'owner@test.local')");
        jdbc.update("INSERT INTO organizations (id, code, name) VALUES (10, 'PS-000001', 'Paw Spa')");
        jdbc.update("INSERT INTO roles (id, code) VALUES (100, 'SHOP_STAFF')");
        jdbc.update("""
                INSERT INTO org_invite_codes (organization_id, code, default_role_id, max_uses, used_count, status, created_by)
                VALUES (10, 'ABCD2345EF', 100, 5, 0, 'ACTIVE', 1)
                """);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM org_invite_codes", Long.class)).isEqualTo(1L);

        // Duplicate code must fail UNIQUE constraint
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO org_invite_codes (organization_id, code, default_role_id, max_uses, used_count, status, created_by)
                VALUES (10, 'ABCD2345EF', 100, 5, 0, 'ACTIVE', 1)
                """)).isInstanceOf(Exception.class);
    }

    @Test
    void createListRevokeAndValidateInviteCodesWithSecureRandomAndNoInternalLeak() {
        OrganizationSummaryDto shopA = createShop(ownerUser.getId(), "PawCare Salon A");
        OrganizationSummaryDto shopB = createShop(otherShopOwner.getId(), "PawCare Salon B");

        Instant futureExpiry = Instant.now().plus(7, ChronoUnit.DAYS);
        OrgInviteCodeViewDto code1 = inviteCodeService.createInviteCode(
                ownerUser.getId(), shopA.id(), shopStaffRole.getId(), 5, futureExpiry
        );
        OrgInviteCodeViewDto code2 = inviteCodeService.createInviteCode(
                ownerUser.getId(), shopA.id(), shopStaffRole.getId(), null, null
        );

        // SecureRandom code length 8..12 & unique
        assertThat(code1.code()).hasSize(10).matches("^[A-Z2-9]{10}$");
        assertThat(code2.code()).hasSize(10).isNotEqualTo(code1.code());
        assertThat(code1.remainingUses()).isEqualTo(5);
        assertThat(code1.effectiveStatus()).isEqualTo(InviteCodeStatus.ACTIVE);
        assertThat(code2.remainingUses()).isNull();

        // Valid code returns minimal public preview without leaking internal metadata
        InviteCodePublicPreviewDto preview = inviteCodeService.validateUsableCode(code1.code());
        assertThat(preview.code()).isEqualTo(code1.code());
        assertThat(preview.organizationName()).isEqualTo("PawCare Salon A");
        assertThat(preview.organizationType()).isEqualTo(OrganizationType.PET_SHOP);
        assertThat(preview.defaultRoleName()).isEqualTo("Nhân viên chăm sóc");

        // Unknown code rejected with generic message
        assertThatThrownBy(() -> inviteCodeService.validateUsableCode("ZZZZ9999AA"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Mã mời không hợp lệ");

        // Cross-org revoke blocked
        assertThatThrownBy(() -> inviteCodeService.revokeCode(otherShopOwner.getId(), shopB.id(), code1.id()))
                .isInstanceOf(ResourceNotFoundException.class);

        // Revoke code1 -> unusable
        OrgInviteCodeViewDto revoked = inviteCodeService.revokeCode(ownerUser.getId(), shopA.id(), code1.id());
        assertThat(revoked.effectiveStatus()).isEqualTo(InviteCodeStatus.REVOKED);
        assertThatThrownBy(() -> inviteCodeService.validateUsableCode(code1.code()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Mã mời không hợp lệ");

        // Expired code -> unusable
        OrgInviteCode entity2 = inviteCodeRepository.findById(code2.id()).orElseThrow();
        entity2.setExpiresAt(Instant.now().minus(1, ChronoUnit.HOURS));
        inviteCodeRepository.saveAndFlush(entity2);
        assertThatThrownBy(() -> inviteCodeService.validateUsableCode(code2.code()))
                .isInstanceOf(BusinessRuleException.class);

        // Exhausted code (usedCount >= maxUses) -> unusable
        OrgInviteCodeViewDto limited = inviteCodeService.createInviteCode(
                ownerUser.getId(), shopA.id(), shopStaffRole.getId(), 1, null
        );
        OrgInviteCode limitedEntity = inviteCodeRepository.findById(limited.id()).orElseThrow();
        limitedEntity.setUsedCount(1);
        inviteCodeRepository.saveAndFlush(limitedEntity);
        assertThat(limitedEntity.resolveEffectiveStatus(Instant.now())).isEqualTo(InviteCodeStatus.EXHAUSTED);
        assertThatThrownBy(() -> inviteCodeService.validateUsableCode(limited.code()))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void blocksPrivilegeEscalationSystemRoleWrongOrgTypeAndUnauthorizedUsers() {
        OrganizationSummaryDto shop = createShop(ownerUser.getId(), "Shop Bảo Mật");
        organizationMemberService.addMember(shop.id(), managerUser.getId(), OrganizationMemberRole.MANAGER);
        organizationMemberService.addMember(shop.id(), staffUser.getId(), OrganizationMemberRole.STAFF);

        // 1. Manager (has MEMBER_MANAGE) CAN create invite code for SHOP_STAFF
        OrgInviteCodeViewDto staffCode = inviteCodeService.createInviteCode(
                managerUser.getId(), shop.id(), shopStaffRole.getId(), 3, null
        );
        assertThat(staffCode.defaultRoleCode()).isEqualTo(PermissionMatrix.ROLE_SHOP_STAFF);

        // 2. Manager CANNOT create invite code for SHOP_OWNER (exceeds manager's permissions!)
        assertThatThrownBy(() -> inviteCodeService.createInviteCode(
                managerUser.getId(), shop.id(), shopOwnerRole.getId(), 1, null))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("vượt quá quyền");

        // Manager's assignableRoles list does NOT include SHOP_OWNER
        List<Role> managerAssignable = inviteCodeService.listAssignableRoles(managerUser.getId(), shop.id());
        assertThat(managerAssignable).extracting(Role::getCode).doesNotContain(PermissionMatrix.ROLE_SHOP_OWNER);

        // 3. Cannot create code with SYSTEM role
        assertThatThrownBy(() -> inviteCodeService.createInviteCode(
                ownerUser.getId(), shop.id(), systemAdminRole.getId(), 1, null))
                .isInstanceOf(BusinessRuleException.class);

        // 4. Cannot create code with HOUSEHOLD role inside PET_SHOP
        assertThatThrownBy(() -> inviteCodeService.createInviteCode(
                ownerUser.getId(), shop.id(), hhMemberRole.getId(), 1, null))
                .isInstanceOf(BusinessRuleException.class);

        // 5. Past expiration date rejected
        assertThatThrownBy(() -> inviteCodeService.createInviteCode(
                ownerUser.getId(), shop.id(), shopStaffRole.getId(), 1, Instant.now().minus(5, ChronoUnit.MINUTES)))
                .isInstanceOf(BusinessRuleException.class);

        // 6. Staff (lacks MEMBER_MANAGE) receives AccessDeniedOrganizationException
        assertThatThrownBy(() -> inviteCodeService.createInviteCode(
                staffUser.getId(), shop.id(), shopStaffRole.getId(), 1, null))
                .isInstanceOf(AccessDeniedOrganizationException.class);
    }

    @Test
    void controllerAllowsOwnerAndReturns403ForStaffWithoutMemberManage() throws Exception {
        OrganizationSummaryDto shop = createShop(ownerUser.getId(), "Shop Controller Test");
        organizationMemberService.addMember(shop.id(), staffUser.getId(), OrganizationMemberRole.STAFF);

        // Owner can view invite codes page
        mockMvc.perform(get("/workspace/invite-codes")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shop.id())
                        .with(user(new CustomUserDetails(ownerUser))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Quản lý mã mời tham gia")));

        // Owner creates a code via POST
        mockMvc.perform(post("/workspace/invite-codes")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shop.id())
                        .with(csrf())
                        .with(user(new CustomUserDetails(ownerUser)))
                        .param("defaultRoleId", String.valueOf(shopStaffRole.getId()))
                        .param("maxUses", "10"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/workspace/invite-codes"));

        List<OrgInviteCodeViewDto> createdCodes = inviteCodeService.listCodes(ownerUser.getId(), shop.id());
        assertThat(createdCodes).hasSize(1);
        Long codeId = createdCodes.get(0).id();

        // Staff (without MEMBER_MANAGE) receives HTTP 403 on GET, POST create, and POST revoke
        mockMvc.perform(get("/workspace/invite-codes")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shop.id())
                        .with(user(new CustomUserDetails(staffUser))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/workspace/invite-codes")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shop.id())
                        .with(csrf())
                        .with(user(new CustomUserDetails(staffUser)))
                        .param("defaultRoleId", String.valueOf(shopStaffRole.getId())))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/workspace/invite-codes/" + codeId + "/revoke")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shop.id())
                        .with(csrf())
                        .with(user(new CustomUserDetails(staffUser))))
                .andExpect(status().isForbidden());

        // Owner revokes via POST
        mockMvc.perform(post("/workspace/invite-codes/" + codeId + "/revoke")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shop.id())
                        .with(csrf())
                        .with(user(new CustomUserDetails(ownerUser))))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/workspace/invite-codes"));

        assertThat(inviteCodeService.listCodes(ownerUser.getId(), shop.id()).get(0).effectiveStatus())
                .isEqualTo(InviteCodeStatus.REVOKED);
    }

    private OrganizationSummaryDto createShop(Long ownerId, String name) {
        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName(name);
        req.setType(OrganizationType.PET_SHOP);
        return organizationService.createOrganization(ownerId, req);
    }

    private Role seedTemplateRole(String code, String name, OrganizationType orgType) {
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
                    return roleRepository.save(r);
                });
    }

    private User createUser(String email, String fullName) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Password123!"));
        u.setFullName(fullName);
        u.setRole(SystemRole.USER);
        u.setStatus(UserStatus.ACTIVE);
        return userRepository.save(u);
    }
}
