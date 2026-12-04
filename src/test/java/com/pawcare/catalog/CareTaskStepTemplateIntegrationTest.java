package com.pawcare.catalog;

import com.pawcare.catalog.dto.CatalogItemDto;
import com.pawcare.catalog.dto.CatalogItemForm;
import com.pawcare.catalog.dto.CatalogStepDto;
import com.pawcare.catalog.dto.CatalogStepForm;
import com.pawcare.catalog.dto.CatalogStepSnapshot;
import com.pawcare.catalog.entity.CareTaskCatalog;
import com.pawcare.catalog.entity.CareTaskStepTemplate;
import com.pawcare.catalog.entity.CatalogItemStatus;
import com.pawcare.catalog.repository.CareTaskCatalogRepository;
import com.pawcare.catalog.repository.CareTaskStepTemplateRepository;
import com.pawcare.catalog.service.CareTaskCatalogService;
import com.pawcare.catalog.service.CareTaskStepTemplateService;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.service.OrganizationService;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class CareTaskStepTemplateIntegrationTest {

    @Autowired
    private CareTaskCatalogService catalogService;
    @Autowired
    private CareTaskStepTemplateService stepService;
    @Autowired
    private CareTaskCatalogRepository catalogRepository;
    @Autowired
    private CareTaskStepTemplateRepository stepRepository;
    @Autowired
    private OrganizationService organizationService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User shopOwner;
    private CareTaskCatalog systemBath;

    @BeforeEach
    void setUp() {
        shopOwner = new User();
        shopOwner.setEmail("step-owner@test.local");
        shopOwner.setPasswordHash(passwordEncoder.encode("Password123!"));
        shopOwner.setFullName("Chủ Shop Step");
        shopOwner.setRole(SystemRole.USER);
        shopOwner.setStatus(UserStatus.ACTIVE);
        shopOwner = userRepository.save(shopOwner);

        systemBath = new CareTaskCatalog();
        systemBath.setOrganization(null);
        systemBath.setCode("SYS-BATH-TEST");
        systemBath.setName("Tắm");
        systemBath.setDefaultDurationMinutes(45);
        systemBath.setBasePrice(new BigDecimal("150000"));
        systemBath.setStatus(CatalogItemStatus.ACTIVE);
        systemBath = catalogRepository.saveAndFlush(systemBath);

        saveSystemStep(systemBath, 1, "Kiểm tra tình trạng lông", 5, true);
        saveSystemStep(systemBath, 2, "Chải lông", 5, false);
        saveSystemStep(systemBath, 3, "Tắm & xả sạch", 15, false);
        saveSystemStep(systemBath, 4, "Sấy & hoàn thiện", 15, true);
    }

    @Test
    void supportsInheritanceWithoutDuplicationCopyOnWriteCustomizationAndSystemProtection() {
        OrganizationSummaryDto shop = createShop(shopOwner.getId(), "Shop Inherit");

        // 1. Shop inherits System Catalog 'Tắm' -> reads 4 steps directly WITHOUT duplicating rows in DB
        CatalogItemForm customForm = new CatalogItemForm();
        customForm.setCode("SHOP-BATH-1");
        customForm.setName("Tắm chuẩn cửa hàng");
        customForm.setDefaultDurationMinutes(50);
        customForm.setBasePrice(new BigDecimal("180000"));
        CatalogItemDto shopBath = catalogService.customizeFromSystemCatalog(
                shopOwner.getId(), shop.id(), systemBath.getId(), customForm
        );

        assertThat(stepRepository.countByCatalogId(shopBath.id())).isZero();
        assertThat(stepService.isInheritingParentSteps(shop.id(), shopBath.id())).isTrue();

        List<CatalogStepDto> inheritedSteps = stepService.getEffectiveSteps(shopOwner.getId(), shop.id(), shopBath.id());
        assertThat(inheritedSteps).hasSize(4);
        assertThat(inheritedSteps).allMatch(CatalogStepDto::inherited);

        // 2. Shop CANNOT edit or add steps directly on System Catalog
        CatalogStepForm stepForm = new CatalogStepForm();
        stepForm.setTitle("Hack bước hệ thống");
        stepForm.setEstimatedMinutes(5);
        assertThatThrownBy(() -> stepService.addStep(shopOwner.getId(), shop.id(), systemBath.getId(), stepForm))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Danh mục hệ thống");

        // 3. Controlled Copy-on-Write: adding a step to shopBath materializes own steps & appends step #5
        //    while leaving System Catalog's 4 steps completely untouched!
        CatalogStepForm extraStep = new CatalogStepForm();
        extraStep.setTitle("Xịt dưỡng lông thơm");
        extraStep.setInstructions("Xịt cách lông 15cm, tránh mắt.");
        extraStep.setEstimatedMinutes(5);
        extraStep.setRequirePhoto(true);
        CatalogStepDto added = stepService.addStep(shopOwner.getId(), shop.id(), shopBath.id(), extraStep);

        assertThat(added.stepOrder()).isEqualTo(5);
        assertThat(added.requirePhoto()).isTrue();
        assertThat(stepService.isInheritingParentSteps(shop.id(), shopBath.id())).isFalse();
        assertThat(stepService.getEffectiveSteps(shopOwner.getId(), shop.id(), shopBath.id())).hasSize(5);
        assertThat(stepRepository.countByCatalogId(systemBath.getId())).isEqualTo(4);
    }

    @Test
    void supportsMultipleStepsReorderingDeletionAndImmutableSnapshots() {
        OrganizationSummaryDto shop = createShop(shopOwner.getId(), "Shop Steps");
        CatalogItemForm itemForm = new CatalogItemForm();
        itemForm.setCode("SHOP-SPA");
        itemForm.setName("Gói Spa Riêng");
        itemForm.setDefaultDurationMinutes(60);
        itemForm.setBasePrice(new BigDecimal("300000"));
        CatalogItemDto shopSpa = catalogService.createOrganizationCatalog(shopOwner.getId(), shop.id(), itemForm);

        CatalogStepDto s1 = stepService.addStep(shopOwner.getId(), shop.id(), shopSpa.id(), buildStep("Bước A", 10, true));
        CatalogStepDto s2 = stepService.addStep(shopOwner.getId(), shop.id(), shopSpa.id(), buildStep("Bước B", 15, false));
        CatalogStepDto s3 = stepService.addStep(shopOwner.getId(), shop.id(), shopSpa.id(), buildStep("Bước C", 20, true));

        // Reorder: move Bước C up -> order becomes A(1), C(2), B(3)
        List<CatalogStepDto> moved = stepService.moveStep(shopOwner.getId(), shop.id(), shopSpa.id(), s3.id(), true);
        assertThat(moved).extracting(CatalogStepDto::title).containsExactly("Bước A", "Bước C", "Bước B");
        assertThat(moved).extracting(CatalogStepDto::stepOrder).containsExactly(1, 2, 3);

        // Take immutable snapshot (as Prompt 18 Appointment will do)
        List<CatalogStepSnapshot> snapshotBeforeEdit = stepService.createExecutionSnapshots(shop.id(), shopSpa.id());
        assertThat(snapshotBeforeEdit).extracting(CatalogStepSnapshot::title).containsExactly("Bước A", "Bước C", "Bước B");

        // Now modify & delete steps on the template -> historical snapshot MUST remain completely unchanged!
        stepService.updateStep(shopOwner.getId(), shop.id(), shopSpa.id(), s1.id(), buildStep("Bước A Đã Sửa", 99, false));
        stepService.deleteStep(shopOwner.getId(), shop.id(), shopSpa.id(), s2.id());

        List<CatalogStepDto> afterChanges = stepService.getEffectiveSteps(shopOwner.getId(), shop.id(), shopSpa.id());
        assertThat(afterChanges).extracting(CatalogStepDto::title).containsExactly("Bước A Đã Sửa", "Bước C");
        assertThat(afterChanges).extracting(CatalogStepDto::stepOrder).containsExactly(1, 2);

        // Snapshot captured earlier is completely unaffected
        assertThat(snapshotBeforeEdit).extracting(CatalogStepSnapshot::title).containsExactly("Bước A", "Bước C", "Bước B");
        assertThat(snapshotBeforeEdit.get(0).estimatedMinutes()).isEqualTo(10);
    }

    private CatalogStepForm buildStep(String title, int minutes, boolean requirePhoto) {
        CatalogStepForm f = new CatalogStepForm();
        f.setTitle(title);
        f.setEstimatedMinutes(minutes);
        f.setRequirePhoto(requirePhoto);
        return f;
    }

    private void saveSystemStep(CareTaskCatalog catalog, int order, String title, int minutes, boolean photo) {
        CareTaskStepTemplate s = new CareTaskStepTemplate();
        s.setCatalog(catalog);
        s.setStepOrder(order);
        s.setTitle(title);
        s.setEstimatedMinutes(minutes);
        s.setRequirePhoto(photo);
        stepRepository.saveAndFlush(s);
    }

    private OrganizationSummaryDto createShop(Long ownerId, String name) {
        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName(name);
        req.setType(OrganizationType.PET_SHOP);
        return organizationService.createOrganization(ownerId, req);
    }
}
