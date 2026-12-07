package com.pawcare.care;

import com.pawcare.care.dto.CareLogDto;
import com.pawcare.care.dto.CareTaskDto;
import com.pawcare.care.dto.CareTaskForm;
import com.pawcare.care.dto.CareTaskPhotoDto;
import com.pawcare.care.entity.CareTaskPhoto;
import com.pawcare.care.entity.CareTaskPhotoType;
import com.pawcare.care.entity.RecurrenceType;
import com.pawcare.care.entity.TaskPriority;
import com.pawcare.care.repository.CareTaskPhotoRepository;
import com.pawcare.care.service.CareLogService;
import com.pawcare.care.service.CareTaskPhotoService;
import com.pawcare.care.service.CareTaskService;
import com.pawcare.catalog.entity.CareTaskCatalog;
import com.pawcare.catalog.entity.CatalogAudienceScope;
import com.pawcare.catalog.entity.CatalogItemStatus;
import com.pawcare.catalog.repository.CareTaskCatalogRepository;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.transaction.TestTransaction;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CareTaskPhotoStorageIntegrationTest {

    // Minimal valid 1x1 PNG bytes (magic bytes 89 50 4E 47 0D 0A 1A 0A)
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
    private CareTaskPhotoService photoService;
    @Autowired
    private CareLogService careLogService;
    @Autowired
    private CareTaskPhotoRepository photoRepository;
    @Autowired
    private CareTaskCatalogRepository catalogRepository;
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

    private User owner;
    private User member;
    private User outsider;
    private Household household;
    private Household outsiderHousehold;
    private Pet pet;
    private CareTaskDto task;
    private final List<String> createdObjectKeys = new ArrayList<>();

    @BeforeEach
    void setUp() {
        owner = createUser("photo-owner@test.local", "Chủ Hộ Photo");
        member = createUser("photo-member@test.local", "Thành Viên Photo");
        outsider = createUser("photo-outsider@test.local", "Người Ngoài Hộ");

        household = createHousehold("Nhà Photo", owner);
        addMember(household, owner, HouseholdRole.OWNER);
        addMember(household, member, HouseholdRole.MEMBER);

        outsiderHousehold = createHousehold("Nhà Khác Photo", outsider);
        addMember(outsiderHousehold, outsider, HouseholdRole.OWNER);

        pet = new Pet();
        pet.setHousehold(household);
        pet.setName("Cà Phê");
        pet.setSpecies(PetSpecies.DOG);
        pet.setStatus(PetStatus.ACTIVE);
        pet = petRepository.saveAndFlush(pet);

        CareTaskCatalog cat = new CareTaskCatalog();
        cat.setOrganization(null);
        cat.setCode("TST-PHOTO-CAT");
        cat.setName("Tắm & Chụp ảnh");
        cat.setDefaultDurationMinutes(30);
        cat.setBasePrice(BigDecimal.ZERO);
        cat.setAudienceScope(CatalogAudienceScope.HOUSEHOLD);
        cat.setStatus(CatalogItemStatus.ACTIVE);
        cat = catalogRepository.saveAndFlush(cat);

        CareTaskForm form = new CareTaskForm();
        form.setPetId(pet.getId());
        form.setCatalogIds(List.of(cat.getId()));
        form.setPriority(TaskPriority.MEDIUM);
        form.setRecurrenceType(RecurrenceType.NONE);
        form.setRecurrenceInterval(1);
        form.setStartDate(LocalDate.of(2026, 12, 27));
        form.setScheduledTime(LocalTime.of(10, 0));
        form.setAssignedToUserId(owner.getId());

        task = careTaskService.createTask(owner.getId(), household.getId(), form);
    }

    @AfterEach
    void cleanUpFiles() {
        Path root = Path.of(storageProperties.getPrivateDir()).toAbsolutePath().normalize();
        for (String key : createdObjectKeys) {
            try {
                Files.deleteIfExists(root.resolve(key).normalize());
            } catch (Exception ignored) {
            }
        }
        createdObjectKeys.clear();
    }

    @Test
    void uploadValidateSecurityDeleteAndCareLogLinkage() throws Exception {
        CustomUserDetails ownerPrincipal = new CustomUserDetails(owner);
        CustomUserDetails memberPrincipal = new CustomUserDetails(member);
        CustomUserDetails outsiderPrincipal = new CustomUserDetails(outsider);

        // 1. Valid BEFORE upload via multipart API
        MockMultipartFile validBefore = new MockMultipartFile(
                "file", "../evil/before.png", "image/png", VALID_PNG
        );
        mockMvc.perform(multipart("/care/api/tasks/" + task.id() + "/photos")
                        .file(validBefore)
                        .param("imageType", "BEFORE")
                        .param("caption", "Lông trước khi tắm")
                        .with(user(ownerPrincipal))
                        .with(csrf())
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, household.getId()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.imageType", is("BEFORE")))
                .andExpect(jsonPath("$.uploadedByUserId", is(owner.getId().intValue())))
                .andExpect(content().string(not(containsString("objectKey"))));

        // 2. Reject MIME spoofing (plain text claiming to be image/png)
        MockMultipartFile spoofed = new MockMultipartFile(
                "file", "fake.png", "image/png", "not-a-real-png-script".getBytes()
        );
        mockMvc.perform(multipart("/care/api/tasks/" + task.id() + "/photos")
                        .file(spoofed)
                        .param("imageType", "AFTER")
                        .with(user(ownerPrincipal))
                        .with(csrf())
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, household.getId()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is("BAD_REQUEST")));

        // 3. Reject unsupported content type
        MockMultipartFile exeFile = new MockMultipartFile(
                "file", "malware.exe", "application/octet-stream", new byte[]{0x4D, 0x5A, 0x00}
        );
        mockMvc.perform(multipart("/care/api/tasks/" + task.id() + "/photos")
                        .file(exeFile)
                        .param("imageType", "OTHER")
                        .with(user(ownerPrincipal))
                        .with(csrf())
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, household.getId()))
                .andExpect(status().isBadRequest());

        // 4. Reject oversized file (> maxPhotoSizeBytes)
        byte[] oversizedBytes = new byte[(int) storageProperties.getMaxPhotoSizeBytes() + 1024];
        System.arraycopy(VALID_PNG, 0, oversizedBytes, 0, VALID_PNG.length);
        MockMultipartFile oversized = new MockMultipartFile(
                "file", "huge.png", "image/png", oversizedBytes
        );
        mockMvc.perform(multipart("/care/api/tasks/" + task.id() + "/photos")
                        .file(oversized)
                        .param("imageType", "AFTER")
                        .with(user(ownerPrincipal))
                        .with(csrf())
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, household.getId()))
                .andExpect(status().isBadRequest());

        // Track persisted photo for cleanup & further assertions
        List<CareTaskPhoto> persisted = photoRepository.findByHouseholdTaskAndOccurrence(
                household.getId(), task.id(), LocalDate.of(2026, 12, 27)
        );
        assertThat(persisted).hasSize(1);
        CareTaskPhoto beforePhoto = persisted.get(0);
        createdObjectKeys.add(beforePhoto.getObjectKey());

        // 5. Protected photo streaming works for household members with nosniff + private cache
        mockMvc.perform(get("/care/photos/" + beforePhoto.getId() + "/content")
                        .with(user(memberPrincipal))
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, household.getId()))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", containsString("private")))
                .andExpect(content().bytes(VALID_PNG));

        // 6. Outsider from another Household guessing photoId -> 403 Forbidden
        mockMvc.perform(get("/care/photos/" + beforePhoto.getId() + "/content")
                        .with(user(outsiderPrincipal))
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, outsiderHousehold.getId()))
                .andExpect(status().isForbidden());

        // 7. Non-uploader MEMBER cannot delete OWNER's photo -> 403 Forbidden
        mockMvc.perform(delete("/care/api/tasks/" + task.id() + "/photos/" + beforePhoto.getId())
                        .with(user(memberPrincipal))
                        .with(csrf())
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, household.getId()))
                .andExpect(status().isForbidden());

        // Upload an AFTER photo by member, then verify member can delete their own unlocked photo?
        // Actually keep AFTER photo to verify CareLog linkage, and upload a separate OTHER photo to test delete!
        CareTaskPhotoDto afterDto = photoService.uploadPhoto(
                member.getId(), household.getId(), task.id(), CareTaskPhotoType.AFTER, null, "Sau khi tắm",
                new MockMultipartFile("file", "after.png", "image/png", VALID_PNG)
        );
        CareTaskPhoto afterEntity = photoRepository.findById(afterDto.id()).orElseThrow();
        createdObjectKeys.add(afterEntity.getObjectKey());

        CareTaskPhotoDto tempOther = photoService.uploadPhoto(
                member.getId(), household.getId(), task.id(), CareTaskPhotoType.OTHER, null, "Ảnh nháp",
                new MockMultipartFile("file", "temp.png", "image/png", VALID_PNG)
        );
        String tempKey = photoRepository.findById(tempOther.id()).orElseThrow().getObjectKey();
        createdObjectKeys.add(tempKey);

        mockMvc.perform(delete("/care/api/tasks/" + task.id() + "/photos/" + tempOther.id())
                        .with(user(memberPrincipal))
                        .with(csrf())
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, household.getId()))
                .andExpect(status().isNoContent());

        // 8. Complete CareTask -> BEFORE & AFTER photos link to CareLog, remain accessible, and cannot be deleted!
        CareLogDto completedLog = careTaskService.completeTask(
                owner.getId(), task.id(), LocalDate.of(2026, 12, 27), "Xong sạch sẽ"
        );

        List<CareLogDto> logs = careLogService.searchHouseholdLogs(
                owner.getId(), household.getId(), pet.getId(), null, null, null
        );
        assertThat(logs).hasSize(1);
        assertThat(logs.get(0).id()).isEqualTo(completedLog.id());
        assertThat(logs.get(0).photos()).hasSize(2);
        assertThat(logs.get(0).photos()).extracting(CareTaskPhotoDto::imageType)
                .containsExactly(CareTaskPhotoType.BEFORE, CareTaskPhotoType.AFTER);

        // Still streamable after completion
        mockMvc.perform(get("/care/photos/" + afterDto.id() + "/content")
                        .with(user(ownerPrincipal))
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, household.getId()))
                .andExpect(status().isOk())
                .andExpect(content().bytes(VALID_PNG));

        // UI rendering verification: task-detail and logs pages render checklist & BEFORE/AFTER photos cleanly
        mockMvc.perform(get("/care/tasks/" + task.id())
                        .with(user(ownerPrincipal))
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, household.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Checklist các bước thực hiện")))
                .andExpect(content().string(containsString("Ảnh minh chứng Trước / Sau")))
                .andExpect(content().string(containsString("care-task-execution.js")))
                .andExpect(content().string(containsString("/care/photos/" + beforePhoto.getId() + "/content")));

        mockMvc.perform(get("/care/logs")
                        .with(user(ownerPrincipal))
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, household.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/care/photos/" + afterDto.id() + "/content")))
                .andExpect(content().string(containsString("2 ảnh")));

        // Deleting a photo bound to CareLog is rejected (400)
        mockMvc.perform(delete("/care/api/tasks/" + task.id() + "/photos/" + beforePhoto.getId())
                        .with(user(ownerPrincipal))
                        .with(csrf())
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, household.getId()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is("BAD_REQUEST")));
    }

    @Test
    void orphanPhysicalFileIsCleanedUpWhenTransactionRollsBack() {
        CareTaskPhotoDto uploaded = photoService.uploadPhoto(
                owner.getId(), household.getId(), task.id(), CareTaskPhotoType.BEFORE, null, "Rollback test",
                new MockMultipartFile("file", "rollback.png", "image/png", VALID_PNG)
        );
        String storedKey = photoRepository.findById(uploaded.id()).orElseThrow().getObjectKey();
        Path physicalPath = Path.of(storageProperties.getPrivateDir())
                .toAbsolutePath()
                .normalize()
                .resolve(storedKey)
                .normalize();
        assertThat(Files.exists(physicalPath)).isTrue();

        // Force rollback of current transaction -> triggers TransactionSynchronization.afterCompletion(ROLLED_BACK)
        TestTransaction.flagForRollback();
        TestTransaction.end();

        assertThat(Files.exists(physicalPath)).isFalse();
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
}
