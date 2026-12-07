package com.pawcare.care;

import com.pawcare.care.dto.CareTaskDto;
import com.pawcare.care.dto.CareTaskForm;
import com.pawcare.care.entity.CareTaskType;
import com.pawcare.care.entity.RecurrenceType;
import com.pawcare.care.entity.TaskPriority;
import com.pawcare.care.service.CareTaskService;
import com.pawcare.catalog.entity.CareTaskCatalog;
import com.pawcare.catalog.entity.CatalogAudienceScope;
import com.pawcare.catalog.entity.CatalogItemStatus;
import com.pawcare.catalog.repository.CareTaskCatalogRepository;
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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CareScheduleChecklistUiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private CareTaskService careTaskService;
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

    @Test
    void rendersChecklistFormValidatesEmptySubmitsMultiItemsPreservesDeactivatedAndLegacySnapshots() throws Exception {
        User owner = new User();
        owner.setEmail("ui-checklist-owner@test.local");
        owner.setPasswordHash(passwordEncoder.encode("Password123!"));
        owner.setFullName("Chủ Hộ Checklist UI");
        owner.setRole(SystemRole.USER);
        owner.setStatus(UserStatus.ACTIVE);
        owner = userRepository.saveAndFlush(owner);

        Household hh = new Household();
        hh.setName("Gia đình Checklist UI");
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

        Pet pet = new Pet();
        pet.setHousehold(hh);
        pet.setName("Pudding");
        pet.setSpecies(PetSpecies.DOG);
        pet.setStatus(PetStatus.ACTIVE);
        pet = petRepository.saveAndFlush(pet);

        CareTaskCatalog hhFeed = createCatalog("HH-UI-FEED", "Cho ăn sáng", 15, CatalogAudienceScope.HOUSEHOLD);
        CareTaskCatalog sysBath = createCatalog("SYS-UI-BATH", "Tắm thư giãn", 45, CatalogAudienceScope.BOTH);
        createCatalog("SYS-UI-SALON", "Cắt tỉa Salon Riêng", 60, CatalogAudienceScope.PET_SHOP);

        CustomUserDetails principal = new CustomUserDetails(owner);

        // 1. GET /care/tasks/new renders dynamic Household Checklist & renamed label "Chú ý (không bắt buộc)"
        mockMvc.perform(get("/care/tasks/new")
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, hh.getId())
                        .with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Công việc cần thực hiện")))
                .andExpect(content().string(containsString("Chú ý (không bắt buộc)")))
                .andExpect(content().string(not(containsString("Mô tả &amp; hướng dẫn"))))
                .andExpect(content().string(containsString("Cho ăn sáng")))
                .andExpect(content().string(containsString("Tắm thư giãn")))
                .andExpect(content().string(not(containsString("Cắt tỉa Salon Riêng"))));

        // 2. POST /care/tasks with empty catalogIds re-renders form with validation message
        mockMvc.perform(post("/care/tasks")
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, hh.getId())
                        .with(user(principal))
                        .with(csrf())
                        .param("petId", pet.getId().toString())
                        .param("priority", "MEDIUM")
                        .param("recurrenceType", "NONE")
                        .param("recurrenceInterval", "1")
                        .param("startDate", "2026-12-20")
                        .param("scheduledTime", "09:00"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Vui lòng chọn ít nhất một công việc chăm sóc.")));

        // 3. POST /care/tasks with 2 catalogIds creates multi-item task (15 + 45 = 60 min)
        MvcResult createResult = mockMvc.perform(post("/care/tasks")
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, hh.getId())
                        .with(user(principal))
                        .with(csrf())
                        .param("petId", pet.getId().toString())
                        .param("catalogIds", hhFeed.getId().toString(), sysBath.getId().toString())
                        .param("priority", "HIGH")
                        .param("recurrenceType", "NONE")
                        .param("recurrenceInterval", "1")
                        .param("startDate", "2026-12-20")
                        .param("scheduledTime", "09:00")
                        .param("description", "Dùng nước ấm 37 độ"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/care/tasks/*"))
                .andReturn();

        String redirectedUrl = createResult.getResponse().getRedirectedUrl();
        assertThat(redirectedUrl).isNotNull();
        Long createdTaskId = Long.parseLong(redirectedUrl.substring(redirectedUrl.lastIndexOf('/') + 1));

        // 4. Detail page shows duration (60 phút), items list, and "Chú ý (không bắt buộc)"
        mockMvc.perform(get("/care/tasks/" + createdTaskId)
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, hh.getId())
                        .with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("60 phút")))
                .andExpect(content().string(containsString("Cho ăn sáng")))
                .andExpect(content().string(containsString("Tắm thư giãn")))
                .andExpect(content().string(containsString("Chú ý (không bắt buộc)")))
                .andExpect(content().string(containsString("Dùng nước ấm 37 độ")));

        // 5. Deactivate 1 catalog -> Edit form preserves deactivated snapshot item without losing data
        sysBath.setStatus(CatalogItemStatus.INACTIVE);
        catalogRepository.saveAndFlush(sysBath);

        mockMvc.perform(get("/care/tasks/" + createdTaskId + "/edit")
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, hh.getId())
                        .with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tắm thư giãn")))
                .andExpect(content().string(containsString("Danh mục đã ngừng sử dụng")));

        // 6. Edit form submission updating to single active catalog (15 min)
        mockMvc.perform(post("/care/tasks/" + createdTaskId + "/edit")
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, hh.getId())
                        .with(user(principal))
                        .with(csrf())
                        .param("petId", pet.getId().toString())
                        .param("catalogIds", hhFeed.getId().toString())
                        .param("priority", "MEDIUM")
                        .param("recurrenceType", "NONE")
                        .param("recurrenceInterval", "1")
                        .param("startDate", "2026-12-20")
                        .param("scheduledTime", "09:30")
                        .param("description", "Chỉ cho ăn sáng"))
                .andExpect(status().is3xxRedirection());

        CareTaskDto afterEdit = careTaskService.getTaskDetail(owner.getId(), createdTaskId);
        assertThat(afterEdit.durationMinutes()).isEqualTo(15);
        assertThat(afterEdit.items()).hasSize(1);

        // 7. Legacy task edit renders preserved snapshot chip cleanly
        CareTaskForm legacyForm = new CareTaskForm();
        legacyForm.setPetId(pet.getId());
        legacyForm.setTitle("Lịch cũ trước nâng cấp");
        legacyForm.setTaskType(CareTaskType.OTHER);
        legacyForm.setPriority(TaskPriority.LOW);
        legacyForm.setRecurrenceType(RecurrenceType.NONE);
        legacyForm.setRecurrenceInterval(1);
        legacyForm.setStartDate(LocalDate.of(2026, 12, 22));
        legacyForm.setScheduledTime(LocalTime.of(15, 0));
        CareTaskDto legacyTask = careTaskService.createTask(owner.getId(), hh.getId(), legacyForm);

        mockMvc.perform(get("/care/tasks/" + legacyTask.id() + "/edit")
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, hh.getId())
                        .with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Lịch cũ trước nâng cấp")))
                .andExpect(content().string(containsString("data-is-edit=\"true\"")))
                .andExpect(content().string(containsString("data-task-id=\"" + legacyTask.id() + "\"")));

        // 8. Smart Time Slot Picker UI elements + conflict re-render preserves form values
        mockMvc.perform(get("/care/tasks/new")
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, hh.getId())
                        .with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("modeTabAssigneeFirst")))
                .andExpect(content().string(containsString("modeTabTimeFirst")))
                .andExpect(content().string(containsString("availabilitySlotGrid")))
                .andExpect(content().string(containsString("availabilityMemberList")))
                .andExpect(content().string(containsString("care-availability-picker.js")));

        // Create assigned task for owner on 2026-12-25 10:00 (15m), then submit overlapping task -> inline error + state kept
        mockMvc.perform(post("/care/tasks")
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, hh.getId())
                        .with(user(principal))
                        .with(csrf())
                        .param("petId", pet.getId().toString())
                        .param("catalogIds", hhFeed.getId().toString())
                        .param("priority", "MEDIUM")
                        .param("recurrenceType", "NONE")
                        .param("recurrenceInterval", "1")
                        .param("startDate", "2026-12-25")
                        .param("scheduledTime", "10:00")
                        .param("assignedToUserId", owner.getId().toString()))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(post("/care/tasks")
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, hh.getId())
                        .with(user(principal))
                        .with(csrf())
                        .param("petId", pet.getId().toString())
                        .param("catalogIds", hhFeed.getId().toString())
                        .param("priority", "HIGH")
                        .param("recurrenceType", "NONE")
                        .param("recurrenceInterval", "1")
                        .param("startDate", "2026-12-25")
                        .param("scheduledTime", "10:05")
                        .param("assignedToUserId", owner.getId().toString())
                        .param("description", "NOTE-KEEP-2234"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Người phụ trách đã có lịch chăm sóc khác")))
                .andExpect(content().string(containsString("NOTE-KEEP-2234")))
                .andExpect(content().string(containsString("value=\"2026-12-25\"")));
    }

    private CareTaskCatalog createCatalog(String code, String name, int mins, CatalogAudienceScope scope) {
        CareTaskCatalog c = new CareTaskCatalog();
        c.setOrganization(null);
        c.setCode(code);
        c.setName(name);
        c.setDefaultDurationMinutes(mins);
        c.setBasePrice(BigDecimal.ZERO);
        c.setAudienceScope(scope);
        c.setStatus(CatalogItemStatus.ACTIVE);
        return catalogRepository.saveAndFlush(c);
    }
}
