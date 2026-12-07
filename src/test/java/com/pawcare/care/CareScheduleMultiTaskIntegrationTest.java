package com.pawcare.care;

import com.pawcare.care.dto.CareLogDto;
import com.pawcare.care.dto.CareTaskDto;
import com.pawcare.care.dto.CareTaskForm;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.entity.CareTaskType;
import com.pawcare.care.entity.RecurrenceType;
import com.pawcare.care.entity.TaskPriority;
import com.pawcare.care.repository.CareTaskItemRepository;
import com.pawcare.care.repository.CareTaskRepository;
import com.pawcare.care.service.CareTaskService;
import com.pawcare.catalog.entity.CareTaskCatalog;
import com.pawcare.catalog.entity.CatalogAudienceScope;
import com.pawcare.catalog.entity.CatalogItemStatus;
import com.pawcare.catalog.repository.CareTaskCatalogRepository;
import com.pawcare.catalog.service.CareTaskCatalogService;
import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.household.repository.HouseholdMemberRepository;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.repository.OrganizationRepository;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class CareScheduleMultiTaskIntegrationTest {

    @Autowired
    private CareTaskService careTaskService;
    @Autowired
    private CareTaskCatalogService catalogService;
    @Autowired
    private CareTaskCatalogRepository catalogRepository;
    @Autowired
    private CareTaskRepository careTaskRepository;
    @Autowired
    private CareTaskItemRepository careTaskItemRepository;
    @Autowired
    private HouseholdRepository householdRepository;
    @Autowired
    private HouseholdMemberRepository householdMemberRepository;
    @Autowired
    private PetRepository petRepository;
    @Autowired
    private OrganizationService organizationService;
    @Autowired
    private OrganizationRepository organizationRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @Transactional
    void supportsSingleAndMultiTaskCreationCalculationValidationEditingSnapshotRecurrenceAndSecurity() {
        User ownerA = createUser("mt-owner-a@test.local", "Chủ Hộ A");
        User ownerB = createUser("mt-owner-b@test.local", "Chủ Hộ B");

        Household hhA = createHousehold(ownerA, "Gia đình Multi A");
        createHousehold(ownerB, "Gia đình Multi B");
        Pet petA = createPet(hhA, "Cún A");

        CreateOrganizationRequest shopReq = new CreateOrganizationRequest();
        shopReq.setName("Shop Isolated");
        shopReq.setType(OrganizationType.PET_SHOP);
        OrganizationSummaryDto shopSummary = organizationService.createOrganization(ownerB.getId(), shopReq);
        Organization shopOrg = organizationRepository.findById(shopSummary.id()).orElseThrow();

        CareTaskCatalog hhFeed = createCatalog(null, "MT-HH-FEED", "Cho ăn", 15, CatalogAudienceScope.HOUSEHOLD, CatalogItemStatus.ACTIVE);
        CareTaskCatalog sysBath = createCatalog(null, "MT-SYS-BATH", "Tắm", 45, CatalogAudienceScope.BOTH, CatalogItemStatus.ACTIVE);
        CareTaskCatalog sysNail = createCatalog(null, "MT-SYS-NAIL", "Cắt móng", 15, CatalogAudienceScope.BOTH, CatalogItemStatus.ACTIVE);
        CareTaskCatalog shopOnlySys = createCatalog(null, "MT-SYS-GROOM", "Cắt tỉa Salon", 60, CatalogAudienceScope.PET_SHOP, CatalogItemStatus.ACTIVE);
        CareTaskCatalog shopPrivate = createCatalog(shopOrg, "MT-SHOP-VIP", "Tắm VIP Shop", 50, CatalogAudienceScope.PET_SHOP, CatalogItemStatus.ACTIVE);
        CareTaskCatalog inactiveHh = createCatalog(null, "MT-HH-OLD", "Công việc cũ", 20, CatalogAudienceScope.HOUSEHOLD, CatalogItemStatus.INACTIVE);

        // Catalog service lists ONLY Household-allowed active system catalogs
        assertThat(catalogService.listActiveHouseholdCatalogs())
                .extracting(c -> c.code())
                .contains("MT-HH-FEED", "MT-SYS-BATH", "MT-SYS-NAIL")
                .doesNotContain("MT-SYS-GROOM", "MT-SHOP-VIP", "MT-HH-OLD");

        // 1. Single-item task creation
        CareTaskForm singleForm = baseForm(petA.getId(), LocalDate.of(2026, 12, 10), LocalTime.of(8, 0));
        singleForm.setCatalogIds(List.of(hhFeed.getId()));
        CareTaskDto single = careTaskService.createTask(ownerA.getId(), hhA.getId(), singleForm);
        assertThat(single.durationMinutes()).isEqualTo(15);
        assertThat(single.scheduledStartAt()).isEqualTo(LocalDateTime.of(2026, 12, 10, 8, 0));
        assertThat(single.scheduledEndAt()).isEqualTo(LocalDateTime.of(2026, 12, 10, 8, 15));
        assertThat(single.items()).hasSize(1);

        // 2, 3, 4, 5. Multi-item creation + overnight calculation + ignores spoofed frontend title
        CareTaskForm multiForm = baseForm(petA.getId(), LocalDate.of(2026, 12, 10), LocalTime.of(23, 30));
        multiForm.setCatalogIds(List.of(sysBath.getId(), sysNail.getId(), hhFeed.getId()));
        multiForm.setTitle("TÊN GIẢ TỪ FRONTEND");
        CareTaskDto multi = careTaskService.createTask(ownerA.getId(), hhA.getId(), multiForm);
        assertThat(multi.durationMinutes()).isEqualTo(75); // 45 + 15 + 15
        assertThat(multi.scheduledStartAt()).isEqualTo(LocalDateTime.of(2026, 12, 10, 23, 30));
        assertThat(multi.scheduledEndAt()).isEqualTo(LocalDateTime.of(2026, 12, 11, 0, 45));
        assertThat(multi.title()).isEqualTo("Tắm, Cắt móng, Cho ăn");
        assertThat(multi.items()).hasSize(3);

        // 6 & 7. Rejects PET_SHOP catalog, other Organization catalog, INACTIVE catalog, empty selection, unknown ID
        CareTaskForm petShopCatForm = baseForm(petA.getId(), LocalDate.of(2026, 12, 11), LocalTime.of(9, 0));
        petShopCatForm.setCatalogIds(List.of(shopOnlySys.getId()));
        assertThatThrownBy(() -> careTaskService.createTask(ownerA.getId(), hhA.getId(), petShopCatForm))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Pet Shop");

        CareTaskForm otherOrgCatForm = baseForm(petA.getId(), LocalDate.of(2026, 12, 11), LocalTime.of(9, 0));
        otherOrgCatForm.setCatalogIds(List.of(shopPrivate.getId()));
        assertThatThrownBy(() -> careTaskService.createTask(ownerA.getId(), hhA.getId(), otherOrgCatForm))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("tổ chức khác");

        CareTaskForm inactiveForm = baseForm(petA.getId(), LocalDate.of(2026, 12, 11), LocalTime.of(9, 0));
        inactiveForm.setCatalogIds(List.of(inactiveHh.getId()));
        assertThatThrownBy(() -> careTaskService.createTask(ownerA.getId(), hhA.getId(), inactiveForm))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("ngừng sử dụng");

        CareTaskForm emptyForm = baseForm(petA.getId(), LocalDate.of(2026, 12, 11), LocalTime.of(9, 0));
        emptyForm.setCatalogIds(List.of());
        emptyForm.setTitle("   ");
        assertThatThrownBy(() -> careTaskService.createTask(ownerA.getId(), hhA.getId(), emptyForm))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("ít nhất một công việc");

        // 8. Edit item list -> recalculates duration & endAt and syncs items
        CareTaskForm editForm = multi.toForm();
        editForm.setCatalogIds(List.of(sysBath.getId(), hhFeed.getId())); // 45 + 15 = 60
        editForm.setScheduledTime(LocalTime.of(10, 0));
        CareTaskDto updated = careTaskService.updateTask(ownerA.getId(), multi.id(), editForm);
        assertThat(updated.durationMinutes()).isEqualTo(60);
        assertThat(updated.scheduledStartAt()).isEqualTo(LocalDateTime.of(2026, 12, 10, 10, 0));
        assertThat(updated.scheduledEndAt()).isEqualTo(LocalDateTime.of(2026, 12, 10, 11, 0));
        assertThat(updated.items()).hasSize(2);

        // 9. Snapshot immutability: mutating catalog does NOT alter existing task's items
        sysBath.setName("Tắm Đổi Tên Sau Này");
        sysBath.setDefaultDurationMinutes(120);
        catalogRepository.saveAndFlush(sysBath);

        CareTaskDto reloaded = careTaskService.getTaskDetail(ownerA.getId(), updated.id());
        assertThat(reloaded.durationMinutes()).isEqualTo(60);
        assertThat(reloaded.items().get(0).itemNameSnapshot()).isEqualTo("Tắm");
        assertThat(reloaded.items().get(0).durationMinutesSnapshot()).isEqualTo(45);

        // 10. Legacy single-task transition path still works
        CareTaskForm legacyForm = baseForm(petA.getId(), LocalDate.of(2026, 12, 12), LocalTime.of(7, 30));
        legacyForm.setTitle("Cho ăn sáng kiểu cũ");
        legacyForm.setTaskType(CareTaskType.FEEDING);
        CareTaskDto legacy = careTaskService.createTask(ownerA.getId(), hhA.getId(), legacyForm);
        assertThat(legacy.durationMinutes()).isEqualTo(30);
        assertThat(legacy.items()).hasSize(1);
        assertThat(legacy.items().get(0).itemNameSnapshot()).isEqualTo("Cho ăn sáng kiểu cũ");

        // 11 & 12. Recurring task advances scheduledStartAt/scheduledEndAt, keeps duration & items, creates enriched CareLog
        CareTaskForm recurringForm = baseForm(petA.getId(), LocalDate.of(2026, 12, 15), LocalTime.of(9, 0));
        recurringForm.setRecurrenceType(RecurrenceType.DAILY);
        recurringForm.setRecurrenceInterval(1);
        recurringForm.setCatalogIds(List.of(hhFeed.getId(), sysNail.getId())); // 15 + 15 = 30
        CareTaskDto recurring = careTaskService.createTask(ownerA.getId(), hhA.getId(), recurringForm);

        CareLogDto log = careTaskService.completeTask(ownerA.getId(), recurring.id(), LocalDate.of(2026, 12, 15), "Xong rất nhanh");
        assertThat(log.durationMinutesSnapshot()).isEqualTo(30);
        assertThat(log.actualStartAt()).isEqualTo(LocalDateTime.of(2026, 12, 15, 9, 0));
        assertThat(log.actualEndAt()).isNotNull();
        assertThat(log.itemsSummarySnapshot()).contains("Cho ăn (15p)", "Cắt móng (15p)");

        CareTaskDto afterRecur = careTaskService.getTaskDetail(ownerA.getId(), recurring.id());
        assertThat(afterRecur.status()).isEqualTo(CareTaskStatus.PENDING);
        assertThat(afterRecur.nextOccurrenceDate()).isEqualTo(LocalDate.of(2026, 12, 16));
        assertThat(afterRecur.scheduledStartAt()).isEqualTo(LocalDateTime.of(2026, 12, 16, 9, 0));
        assertThat(afterRecur.scheduledEndAt()).isEqualTo(LocalDateTime.of(2026, 12, 16, 9, 30));
        assertThat(afterRecur.durationMinutes()).isEqualTo(30);
        assertThat(afterRecur.items()).hasSize(2); // Zero duplicate items!

        // Complete non-recurring task -> cannot edit afterwards (preserves history)
        careTaskService.completeTask(ownerA.getId(), single.id(), LocalDate.of(2026, 12, 10), "Hoàn tất");
        assertThatThrownBy(() -> careTaskService.updateTask(ownerA.getId(), single.id(), single.toForm()))
                .isInstanceOf(BusinessRuleException.class);

        // 13. Cross-Household access blocked
        assertThatThrownBy(() -> careTaskService.createTask(ownerB.getId(), hhA.getId(), singleForm))
                .isInstanceOf(AccessDeniedHouseholdException.class);
        assertThatThrownBy(() -> careTaskService.getTaskDetail(ownerB.getId(), updated.id()))
                .isInstanceOf(AccessDeniedHouseholdException.class);
    }

    @Test
    void rollsBackTransactionCleanlyWhenAnyCatalogInMultiSelectionIsInvalid() {
        String tag = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        User owner = createUser("mt-rb-" + tag + "@test.local", "Chủ Hộ Rollback");
        Household hh = createHousehold(owner, "Gia đình RB " + tag);
        Pet pet = createPet(hh, "Mèo RB");

        CareTaskCatalog validCat = createCatalog(null, "RB-HH-" + tag, "Cho ăn RB", 15, CatalogAudienceScope.HOUSEHOLD, CatalogItemStatus.ACTIVE);
        CareTaskCatalog invalidShopCat = createCatalog(null, "RB-PS-" + tag, "Salon RB", 60, CatalogAudienceScope.PET_SHOP, CatalogItemStatus.ACTIVE);

        try {
            CareTaskForm badMultiForm = baseForm(pet.getId(), LocalDate.of(2026, 12, 20), LocalTime.of(9, 0));
            badMultiForm.setCatalogIds(List.of(validCat.getId(), invalidShopCat.getId()));

            assertThatThrownBy(() -> careTaskService.createTask(owner.getId(), hh.getId(), badMultiForm))
                    .isInstanceOf(BusinessRuleException.class);

            // Transaction rolled back completely: 0 care_tasks and 0 care_task_items persisted
            assertThat(careTaskRepository.countByHouseholdId(hh.getId())).isZero();
        } finally {
            jdbcTemplate.update("DELETE FROM care_task_items WHERE care_task_id IN (SELECT id FROM care_tasks WHERE household_id = ?)", hh.getId());
            jdbcTemplate.update("DELETE FROM care_tasks WHERE household_id = ?", hh.getId());
            jdbcTemplate.update("DELETE FROM pets WHERE household_id = ?", hh.getId());
            jdbcTemplate.update("DELETE FROM household_members WHERE household_id = ?", hh.getId());
            jdbcTemplate.update("DELETE FROM households WHERE id = ?", hh.getId());
            jdbcTemplate.update("DELETE FROM organization_member_roles WHERE member_id IN (SELECT id FROM organization_members WHERE user_id = ?)", owner.getId());
            jdbcTemplate.update("DELETE FROM organization_members WHERE user_id = ?", owner.getId());
            jdbcTemplate.update("DELETE FROM organizations WHERE owner_user_id = ?", owner.getId());
            jdbcTemplate.update("DELETE FROM care_task_catalog WHERE id IN (?, ?)", validCat.getId(), invalidShopCat.getId());
            jdbcTemplate.update("DELETE FROM users WHERE id = ?", owner.getId());
        }
    }

    private CareTaskForm baseForm(Long petId, LocalDate startDate, LocalTime time) {
        CareTaskForm f = new CareTaskForm();
        f.setPetId(petId);
        f.setPriority(TaskPriority.MEDIUM);
        f.setRecurrenceType(RecurrenceType.NONE);
        f.setRecurrenceInterval(1);
        f.setStartDate(startDate);
        f.setScheduledTime(time);
        return f;
    }

    private User createUser(String email, String fullName) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Password123!"));
        u.setFullName(fullName);
        u.setRole(SystemRole.USER);
        u.setStatus(UserStatus.ACTIVE);
        return userRepository.saveAndFlush(u);
    }

    private Household createHousehold(User owner, String name) {
        Household hh = new Household();
        hh.setName(name);
        hh.setStatus(HouseholdStatus.ACTIVE);
        hh.setCreatedBy(owner);
        hh = householdRepository.saveAndFlush(hh);

        HouseholdMember m = new HouseholdMember();
        m.setHousehold(hh);
        m.setUser(owner);
        m.setRole(HouseholdRole.OWNER);
        m.setStatus(MemberStatus.ACTIVE);
        m.setJoinedAt(Instant.now());
        householdMemberRepository.saveAndFlush(m);
        return hh;
    }

    private Pet createPet(Household hh, String name) {
        Pet p = new Pet();
        p.setHousehold(hh);
        p.setName(name);
        p.setSpecies(PetSpecies.DOG);
        p.setStatus(PetStatus.ACTIVE);
        return petRepository.saveAndFlush(p);
    }

    private CareTaskCatalog createCatalog(Organization org, String code, String name, int mins, CatalogAudienceScope scope, CatalogItemStatus status) {
        CareTaskCatalog c = new CareTaskCatalog();
        c.setOrganization(org);
        c.setCode(code);
        c.setName(name);
        c.setDefaultDurationMinutes(mins);
        c.setBasePrice(BigDecimal.ZERO);
        c.setAudienceScope(scope);
        c.setStatus(status);
        return catalogRepository.saveAndFlush(c);
    }
}
