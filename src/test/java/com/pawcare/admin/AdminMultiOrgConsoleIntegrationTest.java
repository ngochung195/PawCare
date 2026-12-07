package com.pawcare.admin;

import com.pawcare.admin.service.AdminCatalogService;
import com.pawcare.admin.service.AdminDashboardService;
import com.pawcare.admin.service.AdminRoleService;
import com.pawcare.catalog.entity.CatalogAudienceScope;
import com.pawcare.catalog.entity.CatalogItemStatus;
import com.pawcare.catalog.repository.CareTaskStepTemplateRepository;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.repository.OrganizationRepository;
import com.pawcare.organization.service.OrganizationService;
import com.pawcare.rbac.entity.Permission;
import com.pawcare.rbac.entity.PermissionModuleGroup;
import com.pawcare.rbac.entity.Role;
import com.pawcare.rbac.entity.RoleScope;
import com.pawcare.rbac.entity.RoleStatus;
import com.pawcare.rbac.repository.PermissionRepository;
import com.pawcare.rbac.repository.RoleRepository;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminMultiOrgConsoleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private OrganizationService organizationService;
    @Autowired
    private OrganizationRepository organizationRepository;
    @Autowired
    private AdminDashboardService adminDashboardService;
    @Autowired
    private AdminRoleService adminRoleService;
    @Autowired
    private AdminCatalogService adminCatalogService;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private PermissionRepository permissionRepository;
    @Autowired
    private CareTaskStepTemplateRepository stepTemplateRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User adminUser;
    private User normalUser;
    private User shopOwner;
    private OrganizationSummaryDto petShop;

    @BeforeEach
    void setUp() {
        adminUser = createUser("admin-p24@test.local", "System Admin P24", SystemRole.ADMIN);
        normalUser = createUser("user-p24@test.local", "Regular User P24", SystemRole.USER);
        shopOwner = createUser("owner-p24@test.local", "Shop Owner P24", SystemRole.USER);

        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName("P24 Admin Test Shop");
        req.setType(OrganizationType.PET_SHOP);
        petShop = organizationService.createOrganization(shopOwner.getId(), req);
    }

    @Test
    void regularUserAndOrganizationOwnerCannotAccessAdminConsole() throws Exception {
        for (String path : List.of("/admin", "/admin/organizations", "/admin/roles", "/admin/catalog")) {
            mockMvc.perform(get(path).with(user(new CustomUserDetails(normalUser))))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get(path).with(user(new CustomUserDetails(shopOwner))))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminDashboardAndOrganizationsAndUserDetailWorkEndToEnd() throws Exception {
        // 1. Dashboard renders with accurate Multi-Org platform stats
        AdminDashboardService.MultiOrgPlatformStats pStats = adminDashboardService.getMultiOrgPlatformStats();
        assertThat(pStats.totalOrganizations()).isGreaterThanOrEqualTo(1L);
        assertThat(pStats.totalPetShops()).isGreaterThanOrEqualTo(1L);
        assertThat(pStats.totalUsers()).isGreaterThanOrEqualTo(3L);

        mockMvc.perform(get("/admin").with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/dashboard"))
                .andExpect(content().string(containsString("Tổng quan nền tảng đa tổ chức")));

        // 2. Organizations list + filter + detail + lock/unlock
        mockMvc.perform(get("/admin/organizations")
                        .param("type", "PET_SHOP")
                        .param("keyword", "P24 Admin Test Shop")
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/organizations"))
                .andExpect(content().string(containsString("P24 Admin Test Shop")));

        mockMvc.perform(get("/admin/organizations/{id}", petShop.id())
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/organization-detail"))
                .andExpect(content().string(containsString("Shop Owner P24")));

        mockMvc.perform(post("/admin/organizations/{id}/lock", petShop.id())
                        .with(user(new CustomUserDetails(adminUser)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/organizations/" + petShop.id()));
        assertThat(organizationRepository.findById(petShop.id()).orElseThrow().getStatus())
                .isEqualTo(OrganizationStatus.LOCKED);

        mockMvc.perform(post("/admin/organizations/{id}/unlock", petShop.id())
                        .with(user(new CustomUserDetails(adminUser)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection());
        assertThat(organizationRepository.findById(petShop.id()).orElseThrow().getStatus())
                .isEqualTo(OrganizationStatus.ACTIVE);

        // 3. User detail shows joined Organizations
        mockMvc.perform(get("/admin/users/{id}", shopOwner.getId())
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/user-detail"))
                .andExpect(content().string(containsString("Tổ chức đang tham gia")))
                .andExpect(content().string(containsString("P24 Admin Test Shop")));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void roleManagementProtectsSystemRolesAndPreventsPrivilegeEscalation() throws Exception {
        // Seed 2 permissions (1 ORG, 1 SYSTEM) if absent in H2 test DB
        Permission orgPerm = permissionRepository.findByCodeIgnoreCase("CUSTOMER_VIEW").orElseGet(() -> {
            Permission p = new Permission();
            p.setCode("CUSTOMER_VIEW");
            p.setName("Xem khách hàng");
            p.setModuleGroup(PermissionModuleGroup.CUSTOMER);
            p.setScope(RoleScope.ORGANIZATION);
            return permissionRepository.saveAndFlush(p);
        });
        Permission sysPerm = permissionRepository.findByCodeIgnoreCase("SYSTEM_ROLE_MANAGE").orElseGet(() -> {
            Permission p = new Permission();
            p.setCode("SYSTEM_ROLE_MANAGE");
            p.setName("Quản lý vai trò hệ thống");
            p.setModuleGroup(PermissionModuleGroup.ROLE);
            p.setScope(RoleScope.SYSTEM);
            return permissionRepository.saveAndFlush(p);
        });

        // Create protected role -> cannot be deleted
        Role protectedRole = new Role();
        protectedRole.setCode("PROTECTED_TEST_ROLE");
        protectedRole.setName("Protected Role");
        protectedRole.setScope(RoleScope.ORGANIZATION);
        protectedRole.setSystemProtected(true);
        protectedRole.setStatus(RoleStatus.ACTIVE);
        protectedRole = roleRepository.saveAndFlush(protectedRole);

        Long protectedId = protectedRole.getId();
        assertThatThrownBy(() -> adminRoleService.deleteRole(adminUser.getId(), protectedId))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("được bảo vệ");

        // Create custom org role -> cannot assign SYSTEM permission
        Role customRole = adminRoleService.createRole(
                adminUser.getId(), "CUSTOM_SUPERVISOR", "Giám sát viên", "Mô tả",
                RoleScope.ORGANIZATION, OrganizationType.PET_SHOP, List.of(orgPerm.getCode())
        );
        assertThatThrownBy(() -> adminRoleService.updateRolePermissions(
                adminUser.getId(), customRole.getId(), List.of(orgPerm.getCode(), sysPerm.getCode())))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("cấp hệ thống");

        // Unused custom role can be deleted cleanly
        adminRoleService.deleteRole(adminUser.getId(), customRole.getId());
        assertThat(roleRepository.findById(customRole.getId())).isEmpty();

        // /admin/roles page renders cleanly
        mockMvc.perform(get("/admin/roles").with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/roles"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void systemCatalogAndStepTemplateManagementWorksCleanly() throws Exception {
        var catalog = adminCatalogService.createSystemCatalog(
                adminUser.getId(), "SYS-P24-TEST", "Dịch vụ spa thử nghiệm", "Mô tả",
                45, new BigDecimal("250000"), CatalogAudienceScope.BOTH
        );
        var s1 = adminCatalogService.addStepTemplate(catalog.getId(), "Bước 1: Chuẩn bị", "Nước ấm", 10, false);
        var s2 = adminCatalogService.addStepTemplate(catalog.getId(), "Bước 2: Tắm gội", "Sữa tắm dịu nhẹ", 20, true);

        // Move step 2 UP -> step 2 becomes order 1
        adminCatalogService.moveStepTemplate(catalog.getId(), s2.getId(), "UP");
        var ordered = stepTemplateRepository.findByCatalogIdOrderByStepOrderAscIdAsc(catalog.getId());
        assertThat(ordered).hasSize(2);
        assertThat(ordered.get(0).getId()).isEqualTo(s2.getId());
        assertThat(ordered.get(1).getId()).isEqualTo(s1.getId());

        // Toggle status ACTIVE -> INACTIVE
        var toggled = adminCatalogService.toggleSystemCatalogStatus(adminUser.getId(), catalog.getId());
        assertThat(toggled.getStatus()).isEqualTo(CatalogItemStatus.INACTIVE);

        // Catalog pages render cleanly
        mockMvc.perform(get("/admin/catalog").with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/catalog"))
                .andExpect(content().string(containsString("Dịch vụ spa thử nghiệm")));

        mockMvc.perform(get("/admin/catalog/{id}", catalog.getId()).with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/catalog-detail"))
                .andExpect(content().string(containsString("Bước 2: Tắm gội")));
    }

    private User createUser(String email, String fullName, SystemRole role) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Password123!"));
        u.setFullName(fullName);
        u.setRole(role);
        u.setStatus(UserStatus.ACTIVE);
        return userRepository.saveAndFlush(u);
    }
}
