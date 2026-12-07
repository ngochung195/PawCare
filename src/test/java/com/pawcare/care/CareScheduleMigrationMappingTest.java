package com.pawcare.care;

import com.pawcare.care.entity.CareLog;
import com.pawcare.care.entity.CareTask;
import com.pawcare.care.entity.CareTaskItem;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.entity.CareTaskType;
import com.pawcare.care.repository.CareLogRepository;
import com.pawcare.care.repository.CareTaskItemRepository;
import com.pawcare.care.repository.CareTaskRepository;
import com.pawcare.catalog.entity.CareTaskCatalog;
import com.pawcare.catalog.entity.CatalogAudienceScope;
import com.pawcare.catalog.entity.CatalogItemStatus;
import com.pawcare.catalog.repository.CareTaskCatalogRepository;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.service.OrganizationService;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class CareScheduleMigrationMappingTest {

    @Autowired
    private CareTaskCatalogRepository catalogRepository;
    @Autowired
    private CareTaskRepository careTaskRepository;
    @Autowired
    private CareTaskItemRepository careTaskItemRepository;
    @Autowired
    private CareLogRepository careLogRepository;
    @Autowired
    private HouseholdRepository householdRepository;
    @Autowired
    private PetRepository petRepository;
    @Autowired
    private OrganizationService organizationService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void separatesHouseholdAndPetShopCatalogScopesAndMapsMultiItemsAndOvernightWindow() {
        User owner = new User();
        owner.setEmail("v28-mapping-owner@test.local");
        owner.setPasswordHash(passwordEncoder.encode("Password123!"));
        owner.setFullName("Chủ Hộ V28");
        owner.setRole(SystemRole.USER);
        owner.setStatus(UserStatus.ACTIVE);
        owner = userRepository.saveAndFlush(owner);

        CreateOrganizationRequest shopReq = new CreateOrganizationRequest();
        shopReq.setName("Shop Scope Test");
        shopReq.setType(OrganizationType.PET_SHOP);
        OrganizationSummaryDto shop = organizationService.createOrganization(owner.getId(), shopReq);

        // Seed 3 system catalogs with distinct audience scopes
        CareTaskCatalog hhOnly = createSystemCatalog("V28-HH-FEED", "Cho ăn", 15, CatalogAudienceScope.HOUSEHOLD);
        CareTaskCatalog shared = createSystemCatalog("V28-SYS-BATH", "Tắm", 45, CatalogAudienceScope.BOTH);
        CareTaskCatalog shopOnly = createSystemCatalog("V28-SYS-GROOM", "Cắt tỉa", 60, CatalogAudienceScope.PET_SHOP);

        // 1. Pet Shop visibility: sees PET_SHOP & BOTH, NEVER HOUSEHOLD
        List<CareTaskCatalog> shopVisible = catalogRepository.searchForOrganization(shop.id(), "SYSTEM", CatalogItemStatus.ACTIVE, null);
        assertThat(shopVisible).extracting(CareTaskCatalog::getCode)
                .contains("V28-SYS-BATH", "V28-SYS-GROOM")
                .doesNotContain("V28-HH-FEED");
        assertThat(catalogRepository.findVisibleByIdForOrganization(hhOnly.getId(), shop.id())).isEmpty();

        // 2. Household visibility: sees HOUSEHOLD & BOTH, NEVER PET_SHOP
        List<CareTaskCatalog> hhVisible = catalogRepository.findActiveHouseholdCatalogs();
        assertThat(hhVisible).extracting(CareTaskCatalog::getCode)
                .contains("V28-HH-FEED", "V28-SYS-BATH")
                .doesNotContain("V28-SYS-GROOM");

        // 3. CareTask overnight window (23:30 + 60 min -> next day 00:30) + multi CareTaskItems + CareLog snapshot
        Household hh = new Household();
        hh.setName("Gia đình V28");
        hh.setStatus(HouseholdStatus.ACTIVE);
        hh.setCreatedBy(owner);
        hh = householdRepository.saveAndFlush(hh);

        Pet pet = new Pet();
        pet.setHousehold(hh);
        pet.setName("Bi");
        pet.setSpecies(PetSpecies.DOG);
        pet.setStatus(PetStatus.ACTIVE);
        pet = petRepository.saveAndFlush(pet);

        CareTask task = new CareTask();
        task.setHousehold(hh);
        task.setPet(pet);
        task.setTitle("Cho ăn, Tắm");
        task.setTaskType(CareTaskType.BATHING);
        task.setStartDate(LocalDate.of(2026, 12, 10));
        task.setNextOccurrenceDate(LocalDate.of(2026, 12, 10));
        task.setScheduledTime(LocalTime.of(23, 30));
        task.setDurationMinutes(60);
        task.setStatus(CareTaskStatus.PENDING);
        task.setCreatedBy(owner);

        CareTaskItem item1 = new CareTaskItem();
        item1.setCatalog(hhOnly);
        item1.setItemNameSnapshot("Cho ăn");
        item1.setTaskTypeSnapshot(CareTaskType.FEEDING);
        item1.setDurationMinutesSnapshot(15);
        item1.setSortOrder(1);

        CareTaskItem item2 = new CareTaskItem();
        item2.setCatalog(shared);
        item2.setItemNameSnapshot("Tắm");
        item2.setTaskTypeSnapshot(CareTaskType.BATHING);
        item2.setDurationMinutesSnapshot(45);
        item2.setSortOrder(2);

        task.replaceItems(List.of(item1, item2));
        CareTask savedTask = careTaskRepository.saveAndFlush(task);

        assertThat(savedTask.getVersion()).isNotNull();
        assertThat(savedTask.getScheduledStartAt()).isEqualTo(LocalDateTime.of(2026, 12, 10, 23, 30));
        assertThat(savedTask.getScheduledEndAt()).isEqualTo(LocalDateTime.of(2026, 12, 11, 0, 30));

        List<CareTaskItem> loadedItems = careTaskItemRepository.findByCareTaskIdOrderBySortOrder(savedTask.getId());
        assertThat(loadedItems).hasSize(2);
        assertThat(loadedItems.get(0).getItemNameSnapshot()).isEqualTo("Cho ăn");
        assertThat(loadedItems.get(1).getDurationMinutesSnapshot()).isEqualTo(45);

        // 4. CareLog extended snapshot columns
        CareLog log = new CareLog();
        log.setHousehold(hh);
        log.setCareTask(savedTask);
        log.setPet(pet);
        log.setOccurrenceDate(LocalDate.of(2026, 12, 10));
        log.setTaskTitleSnapshot(savedTask.getTitle());
        log.setTaskTypeSnapshot(savedTask.getTaskType());
        log.setStatus(CareTaskStatus.COMPLETED);
        log.setPerformedBy(owner);
        log.setPerformedAt(Instant.now());
        log.setDurationMinutesSnapshot(60);
        log.setActualStartAt(LocalDateTime.of(2026, 12, 10, 23, 30));
        log.setActualEndAt(LocalDateTime.of(2026, 12, 11, 0, 30));
        log.setItemsSummarySnapshot("Cho ăn (15p), Tắm (45p)");
        CareLog savedLog = careLogRepository.saveAndFlush(log);
        assertThat(savedLog.getDurationMinutesSnapshot()).isEqualTo(60);
        assertThat(savedLog.getItemsSummarySnapshot()).isEqualTo("Cho ăn (15p), Tắm (45p)");
    }

    private CareTaskCatalog createSystemCatalog(String code, String name, int mins, CatalogAudienceScope scope) {
        CareTaskCatalog c = new CareTaskCatalog();
        c.setOrganization(null);
        c.setCode(code);
        c.setName(name);
        c.setDefaultDurationMinutes(mins);
        c.setBasePrice(BigDecimal.ZERO);
        c.setStatus(CatalogItemStatus.ACTIVE);
        c.setAudienceScope(scope);
        return catalogRepository.saveAndFlush(c);
    }
}
