package com.pawcare.care;

import com.pawcare.care.dto.CareLogDto;
import com.pawcare.care.dto.CareTaskChecklistResponse;
import com.pawcare.care.dto.CareTaskDto;
import com.pawcare.care.dto.CareTaskForm;
import com.pawcare.care.dto.CareTaskPhotoDto;
import com.pawcare.care.entity.CareLog;
import com.pawcare.care.entity.CareTask;
import com.pawcare.care.entity.CareTaskPhoto;
import com.pawcare.care.entity.CareTaskPhotoType;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.entity.CareTaskType;
import com.pawcare.care.entity.RecurrenceType;
import com.pawcare.care.entity.TaskPriority;
import com.pawcare.care.repository.CareLogRepository;
import com.pawcare.care.repository.CareTaskPhotoRepository;
import com.pawcare.care.repository.CareTaskRepository;
import com.pawcare.care.service.CareTaskPhotoService;
import com.pawcare.care.service.CareTaskService;
import com.pawcare.care.service.CareTaskStepService;
import com.pawcare.catalog.entity.CareTaskCatalog;
import com.pawcare.catalog.entity.CareTaskStepTemplate;
import com.pawcare.catalog.entity.CatalogAudienceScope;
import com.pawcare.catalog.entity.CatalogItemStatus;
import com.pawcare.catalog.repository.CareTaskCatalogRepository;
import com.pawcare.catalog.repository.CareTaskStepTemplateRepository;
import com.pawcare.common.storage.StorageProperties;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.household.repository.HouseholdMemberRepository;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.security.ActiveHouseholdResolver;
import com.pawcare.security.CustomUserDetails;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class HouseholdCareJournalIntegrationTest {

    private static final byte[] VALID_PNG = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
            0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
            0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, (byte) 0xC4,
            (byte) 0x89, 0x00, 0x00, 0x00, 0x0A, 0x49, 0x44, 0x41,
            0x54, 0x78, (byte) 0x9C, 0x63, 0x00, 0x01, 0x00, 0x00,
            0x05, 0x00, 0x01, 0x0D, 0x0A, 0x2D, (byte) 0xB4, 0x00,
            0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44, (byte) 0xAE,
            0x42, 0x60, (byte) 0x82
    };

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private CareTaskService careTaskService;
    @Autowired
    private CareTaskStepService stepService;
    @Autowired
    private CareTaskPhotoService photoService;
    @Autowired
    private CareTaskRepository careTaskRepository;
    @Autowired
    private CareLogRepository careLogRepository;
    @Autowired
    private CareTaskPhotoRepository photoRepository;
    @Autowired
    private CareTaskCatalogRepository catalogRepository;
    @Autowired
    private CareTaskStepTemplateRepository templateRepository;
    @Autowired
    private HouseholdRepository householdRepository;
    @Autowired
    private HouseholdMemberRepository householdMemberRepository;
    @Autowired
    private PetRepository petRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private StorageProperties storageProperties;

    private final List<String> createdKeys = new ArrayList<>();

    @AfterEach
    void cleanup() {
        Path root = Path.of(storageProperties.getPrivateDir()).toAbsolutePath().normalize();
        for (String key : createdKeys) {
            try {
                Files.deleteIfExists(root.resolve(key).normalize());
            } catch (Exception ignored) {
            }
        }
        createdKeys.clear();
    }

    @Test
    void journalListDetailSnapshotImmutabilityLegacyCompatAndSecurityIsolation() throws Exception {
        User owner = createUser("jrn-owner@test.local", "Chủ Hộ Journal");
        User outsider = createUser("jrn-outsider@test.local", "Người Ngoài Journal");

        Household hh = createHousehold("Nhà Journal", owner);
        addMember(hh, owner, HouseholdRole.OWNER);

        Household otherHh = createHousehold("Nhà Khác Journal", outsider);
        addMember(otherHh, outsider, HouseholdRole.OWNER);

        Pet pet = createPet(hh, "Bơ");
        Pet otherPet = createPet(otherHh, "Xù");

        CareTaskCatalog cat = new CareTaskCatalog();
        cat.setOrganization(null);
        cat.setCode("TST-JRN-CAT");
        cat.setName("Tắm thảo dược gốc");
        cat.setDefaultDurationMinutes(40);
        cat.setBasePrice(BigDecimal.ZERO);
        cat.setAudienceScope(CatalogAudienceScope.HOUSEHOLD);
        cat.setStatus(CatalogItemStatus.ACTIVE);
        cat = catalogRepository.saveAndFlush(cat);

        CareTaskStepTemplate tpl = new CareTaskStepTemplate();
        tpl.setCatalog(cat);
        tpl.setStepOrder(1);
        tpl.setTitle("Bước tắm gốc");
        tpl.setInstructions("Hướng dẫn gốc");
        tpl.setEstimatedMinutes(20);
        tpl.setRequirePhoto(true);
        tpl = templateRepository.saveAndFlush(tpl);

        // 1. Create task, complete step, upload BEFORE & AFTER photos, complete task -> CareLog
        LocalDate d1 = LocalDate.of(2026, 12, 28);
        CareTaskForm form = new CareTaskForm();
        form.setPetId(pet.getId());
        form.setCatalogIds(List.of(cat.getId()));
        form.setPriority(TaskPriority.MEDIUM);
        form.setRecurrenceType(RecurrenceType.NONE);
        form.setRecurrenceInterval(1);
        form.setStartDate(d1);
        form.setScheduledTime(LocalTime.of(9, 0));
        form.setAssignedToUserId(owner.getId());

        CareTaskDto created = careTaskService.createTask(owner.getId(), hh.getId(), form);
        CareTaskChecklistResponse cl = stepService.getChecklist(owner.getId(), hh.getId(), created.id());
        stepService.completeStep(owner.getId(), hh.getId(), created.id(), cl.steps().get(0).id(), "Làm rất kỹ");

        CareTaskPhotoDto before = photoService.uploadPhoto(
                owner.getId(), hh.getId(), created.id(), CareTaskPhotoType.BEFORE, null, "Trước",
                new MockMultipartFile("file", "b.png", "image/png", VALID_PNG)
        );
        CareTaskPhotoDto after = photoService.uploadPhoto(
                owner.getId(), hh.getId(), created.id(), CareTaskPhotoType.AFTER, null, "Sau",
                new MockMultipartFile("file", "a.png", "image/png", VALID_PNG)
        );
        createdKeys.add(photoRepository.findById(before.id()).orElseThrow().getObjectKey());
        createdKeys.add(photoRepository.findById(after.id()).orElseThrow().getObjectKey());

        CareLogDto richLog = careTaskService.completeTask(owner.getId(), created.id(), d1, "Bé rất ngoan");

        // Mutate live Catalog & Template AFTER completion -> Journal snapshots must NOT change!
        cat.setName("TÊN CATALOG ĐÃ ĐỔI");
        catalogRepository.saveAndFlush(cat);
        tpl.setTitle("TÊN TEMPLATE ĐÃ ĐỔI");
        templateRepository.saveAndFlush(tpl);

        // 2. Create a legacy-style CareLog without steps, photos, durationMinutesSnapshot, itemsSummarySnapshot
        CareTask legacyTask = new CareTask();
        legacyTask.setHousehold(hh);
        legacyTask.setPet(pet);
        legacyTask.setTitle("Lịch cũ trước 22.4");
        legacyTask.setTaskType(CareTaskType.FEEDING);
        legacyTask.setPriority(TaskPriority.LOW);
        legacyTask.setRecurrenceType(RecurrenceType.NONE);
        legacyTask.setRecurrenceInterval(1);
        legacyTask.setStartDate(d1.minusDays(5));
        legacyTask.setScheduledTime(LocalTime.of(7, 0));
        legacyTask.setDurationMinutes(15);
        legacyTask.setStatus(CareTaskStatus.COMPLETED);
        legacyTask.setCreatedBy(owner);
        legacyTask = careTaskRepository.saveAndFlush(legacyTask);

        CareLog legacyLog = new CareLog();
        legacyLog.setHousehold(hh);
        legacyLog.setCareTask(legacyTask);
        legacyLog.setPet(pet);
        legacyLog.setOccurrenceDate(d1.minusDays(5));
        legacyLog.setTaskTitleSnapshot("Lịch cũ trước 22.4");
        legacyLog.setTaskTypeSnapshot(CareTaskType.FEEDING);
        legacyLog.setStatus(CareTaskStatus.COMPLETED);
        legacyLog.setPerformedBy(owner);
        legacyLog.setPerformedAt(Instant.now().minusSeconds(3600));
        legacyLog = careLogRepository.saveAndFlush(legacyLog);

        CustomUserDetails ownerPrincipal = new CustomUserDetails(owner);
        CustomUserDetails outsiderPrincipal = new CustomUserDetails(outsider);

        // 3. List API returns both logs with lightweight counts (no full steps/photos, no objectKey)
        mockMvc.perform(get("/care/api/logs")
                        .with(user(ownerPrincipal))
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, hh.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id", is(richLog.id().intValue())))
                .andExpect(jsonPath("$[0].stepCount", is(1)))
                .andExpect(jsonPath("$[0].completedStepCount", is(1)))
                .andExpect(jsonPath("$[0].photoCount", is(2)))
                .andExpect(jsonPath("$[0].beforePhotoCount", is(1)))
                .andExpect(jsonPath("$[0].afterPhotoCount", is(1)))
                .andExpect(content().string(not(containsString("objectKey"))));

        // Filter onlyWithPhotos=true returns only richLog
        mockMvc.perform(get("/care/api/logs")
                        .param("onlyWithPhotos", "true")
                        .with(user(ownerPrincipal))
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, hh.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id", is(richLog.id().intValue())));

        // 4. Detail API for richLog preserves original snapshot names & groups BEFORE/AFTER photos
        mockMvc.perform(get("/care/api/logs/" + richLog.id())
                        .with(user(ownerPrincipal))
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, hh.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].itemNameSnapshot", is("Tắm thảo dược gốc")))
                .andExpect(jsonPath("$.steps[0].titleSnapshot", is("Bước tắm gốc")))
                .andExpect(jsonPath("$.steps[0].status", is("COMPLETED")))
                .andExpect(jsonPath("$.beforePhotos", hasSize(1)))
                .andExpect(jsonPath("$.afterPhotos", hasSize(1)))
                .andExpect(jsonPath("$.otherPhotos", hasSize(0)))
                .andExpect(content().string(not(containsString("objectKey"))));

        // 5. Detail API for legacyLog works gracefully without errors or fake data
        mockMvc.perform(get("/care/api/logs/" + legacyLog.getId())
                        .with(user(ownerPrincipal))
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, hh.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taskTitleSnapshot", is("Lịch cũ trước 22.4")))
                .andExpect(jsonPath("$.steps", hasSize(0)))
                .andExpect(jsonPath("$.beforePhotos", hasSize(0)));

        // 6. Pet logs API & Cross-household isolation (403)
        mockMvc.perform(get("/care/api/pets/" + pet.getId() + "/logs")
                        .with(user(ownerPrincipal))
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, hh.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        mockMvc.perform(get("/care/api/pets/" + otherPet.getId() + "/logs")
                        .with(user(ownerPrincipal))
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, hh.getId()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/care/api/logs/" + richLog.id())
                        .with(user(outsiderPrincipal))
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, otherHh.getId()))
                .andExpect(status().isForbidden());

        // 7. Care Journal List UI (/care/logs): cover photo, legacy placeholder, filters & pagination
        mockMvc.perform(get("/care/logs")
                        .param("page", "0")
                        .param("size", "1")
                        .with(user(ownerPrincipal))
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, hh.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tắm thảo dược gốc")))
                .andExpect(content().string(containsString("Trang 1 / 2")))
                .andExpect(content().string(containsString("Trang sau")));

        mockMvc.perform(get("/care/logs")
                        .param("page", "1")
                        .param("size", "1")
                        .with(user(ownerPrincipal))
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, hh.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Lịch cũ trước 22.4")))
                .andExpect(content().string(containsString("Chưa có ảnh")));

        // Filter returning 0 results shows distinct "no match" empty state with clear-filter link
        mockMvc.perform(get("/care/logs")
                        .param("keyword", "khong-ton-tai-999")
                        .with(user(ownerPrincipal))
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, hh.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Không có nhật ký phù hợp bộ lọc")));

        // 8. Care Journal Detail UI (/care/logs/{id}): snapshot items, checklist, BEFORE/AFTER gallery & security
        mockMvc.perform(get("/care/logs/" + richLog.id())
                        .with(user(ownerPrincipal))
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, hh.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tắm thảo dược gốc")))
                .andExpect(content().string(containsString("Bước tắm gốc")))
                .andExpect(content().string(containsString("/care/photos/" + before.id() + "/content")))
                .andExpect(content().string(containsString("/care/photos/" + after.id() + "/content")))
                .andExpect(content().string(containsString("journalGalleryModal")))
                .andExpect(content().string(not(containsString("objectKey"))));

        // Legacy CareLog detail renders gracefully without checklist section and with gentle photo empty state
        mockMvc.perform(get("/care/logs/" + legacyLog.getId())
                        .with(user(ownerPrincipal))
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, hh.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Lịch cũ trước 22.4")))
                .andExpect(content().string(containsString("không có ảnh minh chứng đính kèm")))
                .andExpect(content().string(not(containsString("Checklist các bước đã thực hiện"))));

        // Cross-household detail UI blocked -> 403 Forbidden
        mockMvc.perform(get("/care/logs/" + richLog.id())
                        .with(user(outsiderPrincipal))
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, otherHh.getId()))
                .andExpect(status().isForbidden());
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

    private Household createHousehold(String name, User creator) {
        Household h = new Household();
        h.setName(name);
        h.setCreatedBy(creator);
        h.setStatus(HouseholdStatus.ACTIVE);
        return householdRepository.saveAndFlush(h);
    }

    private void addMember(Household hh, User u, HouseholdRole role) {
        HouseholdMember hm = new HouseholdMember();
        hm.setHousehold(hh);
        hm.setUser(u);
        hm.setRole(role);
        hm.setStatus(MemberStatus.ACTIVE);
        hm.setJoinedAt(Instant.now());
        householdMemberRepository.saveAndFlush(hm);
    }

    private Pet createPet(Household hh, String name) {
        Pet p = new Pet();
        p.setHousehold(hh);
        p.setName(name);
        p.setSpecies(PetSpecies.DOG);
        p.setStatus(PetStatus.ACTIVE);
        return petRepository.saveAndFlush(p);
    }
}
