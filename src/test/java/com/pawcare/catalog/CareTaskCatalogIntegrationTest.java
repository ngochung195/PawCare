package com.pawcare.catalog;

import com.pawcare.catalog.dto.CatalogItemDto;
import com.pawcare.catalog.dto.CatalogItemForm;
import com.pawcare.catalog.entity.CareTaskCatalog;
import com.pawcare.catalog.entity.CatalogItemStatus;
import com.pawcare.catalog.repository.CareTaskCatalogRepository;
import com.pawcare.catalog.service.CareTaskCatalogService;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.OrganizationMemberRole;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.service.OrganizationMemberService;
import com.pawcare.organization.service.OrganizationService;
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
import org.springframework.security.crypto.password.PasswordEncoder;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CareTaskCatalogIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private CareTaskCatalogService catalogService;
    @Autowired
    private CareTaskCatalogRepository catalogRepository;
    @Autowired
    private OrganizationService organizationService;
    @Autowired
    private OrganizationMemberService organizationMemberService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User adminUser;
    private User shopAOwner;
    private User shopBOwner;
    private User shopAStaff;

    @BeforeEach
    void setUp() {
        adminUser = createUser("cat-admin@test.local", "Quản Trị Viên", SystemRole.ADMIN);
        shopAOwner = createUser("cat-owner-a@test.local", "Chủ Shop Cat A", SystemRole.USER);
        shopBOwner = createUser("cat-owner-b@test.local", "Chủ Shop Cat B", SystemRole.USER);
        shopAStaff = createUser("cat-staff-a@test.local", "Nhân Viên Shop A", SystemRole.USER);
        seedSystemCatalogForH2();
    }

    private void seedSystemCatalogForH2() {
        seedSystemItem("SYS-BATH", "Tắm", 45, "150000");
        seedSystemItem("SYS-DRY", "Sấy lông", 30, "80000");
        seedSystemItem("SYS-GROOM", "Cắt tỉa lông", 60, "250000");
        seedSystemItem("SYS-EAR", "Vệ sinh tai", 15, "50000");
        seedSystemItem("SYS-NAIL", "Cắt móng", 15, "40000");
        seedSystemItem("SYS-BRUSH", "Chải lông", 25, "70000");
        seedSystemItem("SYS-DENTAL", "Vệ sinh răng miệng", 20, "90000");
    }

    private void seedSystemItem(String code, String name, int minutes, String price) {
        if (!catalogRepository.existsByOrganizationIsNullAndCodeIgnoreCase(code)) {
            CareTaskCatalog item = new CareTaskCatalog();
            item.setOrganization(null);
            item.setParentCatalog(null);
            item.setCode(code);
            item.setName(name);
            item.setDefaultDurationMinutes(minutes);
            item.setBasePrice(new BigDecimal(price));
            item.setStatus(CatalogItemStatus.ACTIVE);
            catalogRepository.saveAndFlush(item);
        }
    }

    @Test
    void loadsCanonicalSystemCatalogAndSupportsShopCustomization() {
        OrganizationSummaryDto shopA = createShop(shopAOwner.getId(), "Shop Cat A");

        // 1. System Catalog seeded by V22 has 7 canonical services
        List<CatalogItemDto> systemItems = catalogService.searchCatalog(
                shopAOwner.getId(), shopA.id(), "SYSTEM", null, null
        );
        assertThat(systemItems).hasSize(7);
        assertThat(systemItems).extracting(CatalogItemDto::name)
                .contains("Tắm", "Sấy lông", "Cắt tỉa lông", "Vệ sinh tai", "Cắt móng", "Chải lông", "Vệ sinh răng miệng");

        CatalogItemDto sysBath = systemItems.stream()
                .filter(i -> "SYS-BATH".equals(i.code()))
                .findFirst()
                .orElseThrow();

        // 2. Shop creates a customized service derived from System Catalog (does NOT mutate System Catalog)
        CatalogItemForm customForm = new CatalogItemForm();
        customForm.setCode("SHOP-BATH-VIP");
        customForm.setName("Tắm thảo dược VIP");
        customForm.setDefaultDurationMinutes(60);
        customForm.setBasePrice(new BigDecimal("230000"));
        CatalogItemDto customized = catalogService.customizeFromSystemCatalog(
                shopAOwner.getId(), shopA.id(), sysBath.id(), customForm
        );

        assertThat(customized.organizationId()).isEqualTo(shopA.id());
        assertThat(customized.parentCatalogId()).isEqualTo(sysBath.id());
        assertThat(customized.isCustomizedFromSystem()).isTrue();
        assertThat(customized.defaultDurationMinutes()).isEqualTo(60);
        assertThat(customized.basePrice()).isEqualByComparingTo("230000");

        // Original System Catalog remains completely untouched
        CatalogItemDto sysBathAfter = catalogService.getCatalogDetail(shopAOwner.getId(), shopA.id(), sysBath.id());
        assertThat(sysBathAfter.defaultDurationMinutes()).isEqualTo(45);
        assertThat(sysBathAfter.basePrice()).isEqualByComparingTo("150000");

        // 3. Cannot delete System Catalog item that is currently referenced by a Shop's customized service
        assertThatThrownBy(() -> catalogService.deleteSystemCatalog(adminUser.getId(), sysBath.id()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("đang được");
    }

    @Test
    void enforcesCrossShopIsolationBlocksUnauthorizedSystemEditAndProtectsPermissions() throws Exception {
        OrganizationSummaryDto shopA = createShop(shopAOwner.getId(), "Shop Isol Cat A");
        OrganizationSummaryDto shopB = createShop(shopBOwner.getId(), "Shop Isol Cat B");
        organizationMemberService.addMember(shopA.id(), shopAStaff.getId(), OrganizationMemberRole.STAFF);

        CatalogItemDto sysBath = catalogService.searchCatalog(shopAOwner.getId(), shopA.id(), "SYSTEM", null, "Tắm")
                .get(0);

        // 1. Shop Owner CANNOT edit, toggle, or delete System Catalog directly
        CatalogItemForm hackForm = new CatalogItemForm();
        hackForm.setCode("SYS-BATH");
        hackForm.setName("Tắm bị sửa");
        hackForm.setDefaultDurationMinutes(30);
        hackForm.setBasePrice(BigDecimal.TEN);

        assertThatThrownBy(() -> catalogService.updateOrganizationCatalog(shopAOwner.getId(), shopA.id(), sysBath.id(), hackForm))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Danh mục hệ thống");
        assertThatThrownBy(() -> catalogService.toggleOrganizationCatalogStatus(shopAOwner.getId(), shopA.id(), sysBath.id()))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> catalogService.updateSystemCatalog(shopAOwner.getId(), sysBath.id(), hackForm))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Quản trị viên");

        // 2. Shop A creates its own Organization Catalog item
        CatalogItemForm shopAForm = new CatalogItemForm();
        shopAForm.setCode("COMBO-A1");
        shopAForm.setName("Gói Spa Riêng Shop A");
        shopAForm.setDefaultDurationMinutes(90);
        shopAForm.setBasePrice(new BigDecimal("400000"));
        CatalogItemDto itemA = catalogService.createOrganizationCatalog(shopAOwner.getId(), shopA.id(), shopAForm);

        // Toggle status ACTIVE -> INACTIVE -> ACTIVE
        CatalogItemDto inactive = catalogService.toggleOrganizationCatalogStatus(shopAOwner.getId(), shopA.id(), itemA.id());
        assertThat(inactive.status()).isEqualTo(CatalogItemStatus.INACTIVE);
        CatalogItemDto reactivated = catalogService.toggleOrganizationCatalogStatus(shopAOwner.getId(), shopA.id(), itemA.id());
        assertThat(reactivated.status()).isEqualTo(CatalogItemStatus.ACTIVE);

        // 3. Shop B CANNOT view, edit, or delete Shop A's private Catalog item
        assertThatThrownBy(() -> catalogService.getCatalogDetail(shopBOwner.getId(), shopB.id(), itemA.id()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> catalogService.updateOrganizationCatalog(shopBOwner.getId(), shopB.id(), itemA.id(), shopAForm))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(catalogService.searchCatalog(shopBOwner.getId(), shopB.id(), "ORGANIZATION", null, null)).isEmpty();

        // 4. Controller: SHOP_STAFF can VIEW catalog (200) but CANNOT create (403)
        mockMvc.perform(get("/shop/catalog")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopA.id())
                        .with(user(new CustomUserDetails(shopAStaff))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Gói Spa Riêng Shop A")));

        mockMvc.perform(post("/shop/catalog")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopA.id())
                        .with(csrf())
                        .with(user(new CustomUserDetails(shopAStaff)))
                        .param("code", "HACK-1")
                        .param("name", "Hack")
                        .param("defaultDurationMinutes", "30")
                        .param("basePrice", "10000"))
                .andExpect(status().isForbidden());
    }

    private OrganizationSummaryDto createShop(Long ownerId, String name) {
        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName(name);
        req.setType(OrganizationType.PET_SHOP);
        return organizationService.createOrganization(ownerId, req);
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
