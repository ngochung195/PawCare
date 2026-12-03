package com.pawcare.rbac;

import com.pawcare.common.exception.AccessDeniedOrganizationException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.household.dto.HouseholdForm;
import com.pawcare.household.dto.HouseholdSummaryDto;
import com.pawcare.household.entity.Household;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.household.service.HouseholdService;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrganizationMemberDto;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.OrganizationMemberRole;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.service.OrganizationMemberService;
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
import com.pawcare.security.OrganizationAccessGuard;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PermissionEngineIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private PermissionCheckService permissionCheckService;
    @Autowired
    private OrganizationAccessGuard organizationAccessGuard;
    @Autowired
    private RbacRoleService rbacRoleService;
    @Autowired
    private OrganizationService organizationService;
    @Autowired
    private OrganizationMemberService organizationMemberService;
    @Autowired
    private HouseholdService householdService;
    @Autowired
    private HouseholdRepository householdRepository;
    @Autowired
    private PermissionRepository permissionRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User ownerUser;
    private User memberUser;
    private User managerUser;
    private User receptionistUser;
    private User staffUser;
    private User systemAdminUser;

    @BeforeEach
    void setUp() {
        ownerUser = createUser("pe-owner@test.local", "Chủ Sở Hữu", SystemRole.USER);
        memberUser = createUser("pe-member@test.local", "Thành Viên", SystemRole.USER);
        managerUser = createUser("pe-manager@test.local", "Quản Lý", SystemRole.USER);
        receptionistUser = createUser("pe-recep@test.local", "Lễ Tân", SystemRole.USER);
        staffUser = createUser("pe-staff@test.local", "Nhân Viên", SystemRole.USER);
        systemAdminUser = createUser("pe-sysadmin@test.local", "System Admin", SystemRole.ADMIN);
    }

    @Test
    void enforcesPermissionMatrixAcrossHouseholdAndPetShopRoles() {
        // 1. Household: OWNER vs MEMBER
        HouseholdForm hhForm = new HouseholdForm();
        hhForm.setName("Nhà An Khang");
        HouseholdSummaryDto hhDto = householdService.createHousehold(ownerUser.getId(), hhForm);
        Household household = householdRepository.findById(hhDto.id()).orElseThrow();
        Long hhOrgId = household.getOrganization().getId();

        organizationMemberService.addMember(hhOrgId, memberUser.getId(), OrganizationMemberRole.MEMBER);

        assertThat(permissionCheckService.hasPermission(ownerUser.getId(), hhOrgId, PermissionMatrix.ORG_MANAGE)).isTrue();
        assertThat(permissionCheckService.hasPermission(ownerUser.getId(), hhOrgId, PermissionMatrix.MEMBER_MANAGE)).isTrue();
        assertThat(permissionCheckService.getMemberRoles(ownerUser.getId(), hhOrgId)).contains(PermissionMatrix.ROLE_HH_OWNER);

        assertThat(permissionCheckService.hasPermission(memberUser.getId(), hhOrgId, PermissionMatrix.PET_MANAGE)).isTrue();
        assertThat(permissionCheckService.hasPermission(memberUser.getId(), hhOrgId, PermissionMatrix.JOURNAL_WRITE)).isTrue();
        assertThat(permissionCheckService.hasPermission(memberUser.getId(), hhOrgId, PermissionMatrix.ORG_MANAGE)).isFalse();
        assertThat(permissionCheckService.hasPermission(memberUser.getId(), hhOrgId, PermissionMatrix.MEMBER_MANAGE)).isFalse();

        assertThatThrownBy(() -> organizationAccessGuard.requirePermission(
                memberUser.getId(), hhOrgId, OrganizationType.HOUSEHOLD, PermissionMatrix.ORG_MANAGE))
                .isInstanceOf(AccessDeniedOrganizationException.class);

        // 2. Pet Shop: OWNER, MANAGER, RECEPTIONIST, STAFF
        OrganizationSummaryDto shop = createShop(ownerUser.getId(), "PawCare Salon Q1");
        organizationMemberService.addMember(shop.id(), managerUser.getId(), OrganizationMemberRole.MANAGER);
        OrganizationMemberDto recepMember = organizationMemberService.addMember(
                shop.id(), receptionistUser.getId(), OrganizationMemberRole.STAFF
        );
        organizationMemberService.addMember(shop.id(), staffUser.getId(), OrganizationMemberRole.STAFF);

        // Assign explicit SHOP_RECEPTIONIST dynamic role to receptionistUser
        Permission pOrgView = seedPermission(PermissionMatrix.ORG_VIEW, PermissionModuleGroup.ORGANIZATION, RoleScope.ORGANIZATION);
        Permission pCustomerManage = seedPermission(PermissionMatrix.CUSTOMER_MANAGE, PermissionModuleGroup.CUSTOMER, RoleScope.ORGANIZATION);
        Permission pApptManage = seedPermission(PermissionMatrix.APPOINTMENT_MANAGE, PermissionModuleGroup.APPOINTMENT, RoleScope.ORGANIZATION);
        Role recepRole = seedTemplateRole(
                PermissionMatrix.ROLE_SHOP_RECEPTIONIST,
                OrganizationType.PET_SHOP,
                Set.of(pOrgView, pCustomerManage, pApptManage)
        );
        rbacRoleService.assignRoleToMember(recepMember.id(), recepRole.getId(), ownerUser.getId());

        // SHOP_OWNER has shop permissions but NEVER SYSTEM permissions
        assertThat(permissionCheckService.hasPermission(ownerUser.getId(), shop.id(), PermissionMatrix.ORG_MANAGE)).isTrue();
        assertThat(permissionCheckService.hasPermission(ownerUser.getId(), shop.id(), PermissionMatrix.ROLE_MANAGE)).isTrue();
        assertThat(permissionCheckService.hasPermission(ownerUser.getId(), shop.id(), PermissionMatrix.SYSTEM_ROLE_MANAGE)).isFalse();
        assertThat(permissionCheckService.hasPermission(ownerUser.getId(), shop.id(), "SYSTEM_ADMIN")).isFalse();

        // SHOP_MANAGER has operational management permissions, not ORG_MANAGE / ROLE_MANAGE
        assertThat(permissionCheckService.hasPermission(managerUser.getId(), shop.id(), PermissionMatrix.EMPLOYEE_MANAGE)).isTrue();
        assertThat(permissionCheckService.hasPermission(managerUser.getId(), shop.id(), PermissionMatrix.SHIFT_MANAGE)).isTrue();
        assertThat(permissionCheckService.hasPermission(managerUser.getId(), shop.id(), PermissionMatrix.APPOINTMENT_MANAGE)).isTrue();
        assertThat(permissionCheckService.hasPermission(managerUser.getId(), shop.id(), PermissionMatrix.ORG_MANAGE)).isFalse();
        assertThat(permissionCheckService.hasPermission(managerUser.getId(), shop.id(), PermissionMatrix.ROLE_MANAGE)).isFalse();

        // SHOP_RECEPTIONIST has CUSTOMER_MANAGE + APPOINTMENT_MANAGE, not EMPLOYEE_MANAGE
        assertThat(permissionCheckService.getMemberRoles(receptionistUser.getId(), shop.id()))
                .containsExactly(PermissionMatrix.ROLE_SHOP_RECEPTIONIST);
        assertThat(permissionCheckService.hasPermission(receptionistUser.getId(), shop.id(), PermissionMatrix.CUSTOMER_MANAGE)).isTrue();
        assertThat(permissionCheckService.hasPermission(receptionistUser.getId(), shop.id(), PermissionMatrix.APPOINTMENT_MANAGE)).isTrue();
        assertThat(permissionCheckService.hasPermission(receptionistUser.getId(), shop.id(), PermissionMatrix.EMPLOYEE_MANAGE)).isFalse();

        // SHOP_STAFF cannot access Manager permissions
        assertThat(permissionCheckService.hasPermission(staffUser.getId(), shop.id(), PermissionMatrix.APPOINTMENT_VIEW_OWN)).isTrue();
        assertThat(permissionCheckService.hasPermission(staffUser.getId(), shop.id(), PermissionMatrix.EXECUTION_PERFORM)).isTrue();
        assertThat(permissionCheckService.hasPermission(staffUser.getId(), shop.id(), PermissionMatrix.JOURNAL_WRITE)).isTrue();
        assertThat(permissionCheckService.hasPermission(staffUser.getId(), shop.id(), PermissionMatrix.EMPLOYEE_MANAGE)).isFalse();
        assertThat(permissionCheckService.hasPermission(staffUser.getId(), shop.id(), PermissionMatrix.SHIFT_MANAGE)).isFalse();
        assertThat(permissionCheckService.hasPermission(staffUser.getId(), shop.id(), PermissionMatrix.APPOINTMENT_MANAGE)).isFalse();

        assertThatThrownBy(() -> organizationAccessGuard.requirePermission(
                staffUser.getId(), shop.id(), OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE))
                .isInstanceOf(AccessDeniedOrganizationException.class);
    }

    @Test
    void blocksSelfRoleAssignmentSystemAdminGrantAndSystemAdminBypass() {
        OrganizationSummaryDto shop = createShop(ownerUser.getId(), "PawCare Security Shop");
        OrganizationMemberDto staffMember = organizationMemberService.addMember(
                shop.id(), staffUser.getId(), OrganizationMemberRole.STAFF
        );

        Permission pOrgView = seedPermission(PermissionMatrix.ORG_VIEW, PermissionModuleGroup.ORGANIZATION, RoleScope.ORGANIZATION);
        Role managerRole = seedTemplateRole(PermissionMatrix.ROLE_SHOP_MANAGER, OrganizationType.PET_SHOP, Set.of(pOrgView));

        // 1. Staff cannot self-assign SHOP_MANAGER role
        assertThatThrownBy(() -> rbacRoleService.assignRoleToMember(
                staffMember.id(), managerRole.getId(), staffUser.getId()))
                .isInstanceOf(BusinessRuleException.class);

        // 2. Cannot grant SYSTEM_ADMIN role through Organization
        Role sysAdminRole = new Role();
        sysAdminRole.setCode("SYSTEM_ADMIN");
        sysAdminRole.setName("Quản trị toàn nền tảng");
        sysAdminRole.setScope(RoleScope.SYSTEM);
        sysAdminRole.setSystemProtected(true);
        sysAdminRole.setStatus(RoleStatus.ACTIVE);
        Role savedSysRole = roleRepository.save(sysAdminRole);

        assertThatThrownBy(() -> rbacRoleService.assignRoleToMember(
                staffMember.id(), savedSysRole.getId(), ownerUser.getId()))
                .isInstanceOf(BusinessRuleException.class);

        // 3. SystemRole.ADMIN does NOT bypass OrganizationAccessGuard.requirePermission
        assertThat(organizationAccessGuard.hasPermission(systemAdminUser.getId(), shop.id(), PermissionMatrix.ORG_VIEW))
                .isFalse();
        assertThatThrownBy(() -> organizationAccessGuard.requirePermission(
                systemAdminUser.getId(), shop.id(), OrganizationType.PET_SHOP, PermissionMatrix.ORG_VIEW))
                .isInstanceOf(AccessDeniedOrganizationException.class);
    }

    @Test
    void controllerEnforces403AndHidesRestrictedButtonsInUi() throws Exception {
        // Setup Household with OWNER and MEMBER
        HouseholdForm hhForm = new HouseholdForm();
        hhForm.setName("Gia Đình Phân Quyền");
        HouseholdSummaryDto hhDto = householdService.createHousehold(ownerUser.getId(), hhForm);
        Household household = householdRepository.findById(hhDto.id()).orElseThrow();
        organizationMemberService.addMember(household.getOrganization().getId(), memberUser.getId(), OrganizationMemberRole.MEMBER);

        // Owner sees management buttons and can open edit form
        mockMvc.perform(get("/households/" + household.getId())
                        .with(user(new CustomUserDetails(ownerUser))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Chỉnh sửa")))
                .andExpect(content().string(containsString("Khóa hộ gia đình")))
                .andExpect(content().string(containsString("Mời thành viên mới")));

        mockMvc.perform(get("/households/" + household.getId() + "/edit")
                        .with(user(new CustomUserDetails(ownerUser))))
                .andExpect(status().isOk());

        // Member does NOT see owner-only buttons in UI
        mockMvc.perform(get("/households/" + household.getId())
                        .with(user(new CustomUserDetails(memberUser))))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Khóa hộ gia đình"))))
                .andExpect(content().string(not(containsString("Mời thành viên mới"))));

        // Member forging direct GET /edit or POST /lock receives HTTP 403 Forbidden
        mockMvc.perform(get("/households/" + household.getId() + "/edit")
                        .with(user(new CustomUserDetails(memberUser))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/households/" + household.getId() + "/lock")
                        .with(csrf())
                        .with(user(new CustomUserDetails(memberUser))))
                .andExpect(status().isForbidden());

        // Pet Shop: custom role WITHOUT ORG_VIEW receives HTTP 403 on /shop/dashboard
        OrganizationSummaryDto shop = createShop(ownerUser.getId(), "Shop Kiểm Quyền");
        OrganizationMemberDto staffMember = organizationMemberService.addMember(
                shop.id(), staffUser.getId(), OrganizationMemberRole.STAFF
        );
        Permission pJournalWrite = seedPermission(PermissionMatrix.JOURNAL_WRITE, PermissionModuleGroup.JOURNAL, RoleScope.ORGANIZATION);
        Role noOrgViewRole = rbacRoleService.createOrganizationCustomRole(
                shop.id(), "JOURNAL_ONLY", "Chỉ ghi nhật ký", null, List.of(pJournalWrite.getCode())
        );
        rbacRoleService.assignRoleToMember(staffMember.id(), noOrgViewRole.getId(), ownerUser.getId());

        mockMvc.perform(get("/shop/dashboard")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shop.id())
                        .with(user(new CustomUserDetails(staffUser))))
                .andExpect(status().isForbidden());

        // Owner WITH ORG_VIEW succeeds on /shop/dashboard
        mockMvc.perform(get("/shop/dashboard")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shop.id())
                        .with(user(new CustomUserDetails(ownerUser))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Shop Kiểm Quyền")));
    }

    private OrganizationSummaryDto createShop(Long ownerId, String name) {
        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName(name);
        req.setType(OrganizationType.PET_SHOP);
        return organizationService.createOrganization(ownerId, req);
    }

    private Permission seedPermission(String code, PermissionModuleGroup group, RoleScope scope) {
        return permissionRepository.findByCodeIgnoreCase(code).orElseGet(() -> {
            Permission p = new Permission();
            p.setCode(code);
            p.setName(code);
            p.setModuleGroup(group);
            p.setScope(scope);
            return permissionRepository.save(p);
        });
    }

    private Role seedTemplateRole(String code, OrganizationType orgType, Set<Permission> permissions) {
        return roleRepository.findByCodeIgnoreCaseAndOrganizationIsNullAndScope(code, RoleScope.ORGANIZATION)
                .orElseGet(() -> {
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
                });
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
