package com.pawcare.care;

import com.pawcare.care.dto.CareLogDto;
import com.pawcare.care.dto.CareTaskChecklistResponse;
import com.pawcare.care.dto.CareTaskDto;
import com.pawcare.care.dto.CareTaskForm;
import com.pawcare.care.dto.CareTaskStepDto;
import com.pawcare.care.entity.CareLog;
import com.pawcare.care.entity.CareTaskStep;
import com.pawcare.care.entity.CareTaskStepStatus;
import com.pawcare.care.entity.RecurrenceType;
import com.pawcare.care.entity.TaskPriority;
import com.pawcare.care.repository.CareLogRepository;
import com.pawcare.care.repository.CareTaskStepRepository;
import com.pawcare.care.service.CareTaskService;
import com.pawcare.care.service.CareTaskStepService;
import com.pawcare.catalog.entity.CareTaskCatalog;
import com.pawcare.catalog.entity.CareTaskStepTemplate;
import com.pawcare.catalog.entity.CatalogAudienceScope;
import com.pawcare.catalog.entity.CatalogItemStatus;
import com.pawcare.catalog.repository.CareTaskCatalogRepository;
import com.pawcare.catalog.repository.CareTaskStepTemplateRepository;
import com.pawcare.common.exception.BusinessRuleException;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CareTaskStepChecklistIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private CareTaskService careTaskService;
    @Autowired
    private CareTaskStepService stepService;
    @Autowired
    private CareTaskStepRepository stepRepository;
    @Autowired
    private CareLogRepository careLogRepository;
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

    private User owner;
    private User member;
    private User outsider;
    private Household household;
    private Household outsiderHousehold;
    private Pet pet;
    private CareTaskCatalog catalog;
    private CareTaskStepTemplate template1;

    @BeforeEach
    void setUp() {
        owner = createUser("step-owner@test.local", "Chủ Hộ Step");
        member = createUser("step-member@test.local", "Thành Viên Step");
        outsider = createUser("step-outsider@test.local", "Người Ngoài Hộ");

        household = createHousehold("Nhà Checklist", owner);
        addMember(household, owner, HouseholdRole.OWNER);
        addMember(household, member, HouseholdRole.MEMBER);

        outsiderHousehold = createHousehold("Nhà Khác", outsider);
        addMember(outsiderHousehold, outsider, HouseholdRole.OWNER);

        pet = new Pet();
        pet.setHousehold(household);
        pet.setName("Bánh Bao");
        pet.setSpecies(PetSpecies.DOG);
        pet.setStatus(PetStatus.ACTIVE);
        pet = petRepository.saveAndFlush(pet);

        catalog = new CareTaskCatalog();
        catalog.setOrganization(null);
        catalog.setCode("TST-STEP-CAT");
        catalog.setName("Tắm kiểm thử");
        catalog.setDefaultDurationMinutes(30);
        catalog.setBasePrice(BigDecimal.ZERO);
        catalog.setAudienceScope(CatalogAudienceScope.HOUSEHOLD);
        catalog.setStatus(CatalogItemStatus.ACTIVE);
        catalog = catalogRepository.saveAndFlush(catalog);

        template1 = createTemplate(catalog, 1, "Chuẩn bị nước ấm", "Nhiệt độ 37 độ C", 5, false);
        createTemplate(catalog, 2, "Tắm xà phòng chuyên dụng", "Tránh vào mắt tai", 15, true);
    }

    @Test
    void fullChecklistLifecycleSnapshotAdHocEditReorderCompleteSkipSecurityAndRecurrence() throws Exception {
        LocalDate day1 = LocalDate.of(2026, 12, 26);
        CareTaskForm form = new CareTaskForm();
        form.setPetId(pet.getId());
        form.setCatalogIds(List.of(catalog.getId()));
        form.setPriority(TaskPriority.MEDIUM);
        form.setRecurrenceType(RecurrenceType.DAILY);
        form.setRecurrenceInterval(1);
        form.setStartDate(day1);
        form.setScheduledTime(LocalTime.of(9, 0));
        form.setAssignedToUserId(member.getId());

        // 1. Creating CareTask initializes 2 snapshot steps from templates
        CareTaskDto task = careTaskService.createTask(owner.getId(), household.getId(), form);
        CareTaskChecklistResponse initial = stepService.getChecklist(owner.getId(), household.getId(), task.id());
        assertThat(initial.totalSteps()).isEqualTo(2);
        assertThat(initial.steps()).extracting(CareTaskStepDto::titleSnapshot)
                .containsExactly("Chuẩn bị nước ấm", "Tắm xà phòng chuyên dụng");

        // Mutating template afterward must NOT affect existing snapshot!
        template1.setTitle("Tiêu đề template đã bị sửa");
        templateRepository.saveAndFlush(template1);
        assertThat(stepService.getChecklist(owner.getId(), household.getId(), task.id())
                .steps().get(0).titleSnapshot()).isEqualTo("Chuẩn bị nước ấm");

        // 2. Updating CareTask must NOT duplicate steps
        form.setDescription("Cập nhật ghi chú");
        careTaskService.updateTask(owner.getId(), task.id(), form);
        assertThat(stepService.getChecklist(owner.getId(), household.getId(), task.id()).totalSteps()).isEqualTo(2);

        // 3. Add ad-hoc step via API (POST /care/api/tasks/{id}/steps)
        CustomUserDetails memberPrincipal = new CustomUserDetails(member);
        mockMvc.perform(post("/care/api/tasks/" + task.id() + "/steps")
                        .with(user(memberPrincipal))
                        .with(csrf())
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, household.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Kiểm tra da sau tai\",\"instructions\":\"Chú ý vùng da đỏ\",\"estimatedMinutes\":5}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.adHoc", is(true)))
                .andExpect(jsonPath("$.stepOrder", is(3)))
                .andExpect(jsonPath("$.status", is("PENDING")));

        CareTaskChecklistResponse afterAdHoc = stepService.getChecklist(member.getId(), household.getId(), task.id());
        assertThat(afterAdHoc.totalSteps()).isEqualTo(3);
        Long step1Id = afterAdHoc.steps().get(0).id();
        Long step2Id = afterAdHoc.steps().get(1).id();
        Long step3Id = afterAdHoc.steps().get(2).id();

        // 4. Update PENDING step content & reorder via API
        mockMvc.perform(put("/care/api/tasks/" + task.id() + "/steps/" + step3Id)
                        .with(user(memberPrincipal))
                        .with(csrf())
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, household.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Kiểm tra da vùng tai & cổ\",\"notes\":\"Cần nhẹ tay\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titleSnapshot", is("Kiểm tra da vùng tai & cổ")))
                .andExpect(jsonPath("$.notes", is("Cần nhẹ tay")));

        mockMvc.perform(put("/care/api/tasks/" + task.id() + "/steps/reorder")
                        .with(user(memberPrincipal))
                        .with(csrf())
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, household.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderedStepIds\":[" + step2Id + "," + step1Id + "," + step3Id + "]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.steps", hasSize(3)))
                .andExpect(jsonPath("$.steps[0].id", is(step2Id.intValue())))
                .andExpect(jsonPath("$.steps[0].stepOrder", is(1)));

        // 5. Complete step 1 & skip step 2 via API — performer strictly from Security Context (member)
        mockMvc.perform(post("/care/api/tasks/" + task.id() + "/steps/" + step1Id + "/complete")
                        .with(user(memberPrincipal))
                        .with(csrf())
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, household.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notes\":\"Đã chuẩn bị xong\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("COMPLETED")))
                .andExpect(jsonPath("$.performedByUserId", is(member.getId().intValue())))
                .andExpect(jsonPath("$.performedByName", is("Thành Viên Step")));

        // Repeated complete request on same step -> rejected (400), never mutates history
        mockMvc.perform(post("/care/api/tasks/" + task.id() + "/steps/" + step1Id + "/complete")
                        .with(user(memberPrincipal))
                        .with(csrf())
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, household.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notes\":\"Gửi lại\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is("BAD_REQUEST")));

        // Editing already COMPLETED step -> blocked (400)
        mockMvc.perform(put("/care/api/tasks/" + task.id() + "/steps/" + step1Id)
                        .with(user(memberPrincipal))
                        .with(csrf())
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, household.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Cố sửa lịch sử\"}"))
                .andExpect(status().isBadRequest());

        // Skip step 2; leave step 3 PENDING to verify completeTask does NOT auto-complete PENDING steps
        mockMvc.perform(post("/care/api/tasks/" + task.id() + "/steps/" + step2Id + "/skip")
                        .with(user(memberPrincipal))
                        .with(csrf())
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, household.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notes\":\"Bé vừa tắm hôm qua\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("SKIPPED")));

        // 6. Outsider from another Household cannot read or mutate checklist -> 403 Forbidden
        CustomUserDetails outsiderPrincipal = new CustomUserDetails(outsider);
        mockMvc.perform(get("/care/api/tasks/" + task.id() + "/steps")
                        .with(user(outsiderPrincipal))
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, outsiderHousehold.getId()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code", is("FORBIDDEN")));

        mockMvc.perform(post("/care/api/tasks/" + task.id() + "/steps/" + step3Id + "/complete")
                        .with(user(outsiderPrincipal))
                        .with(csrf())
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, outsiderHousehold.getId()))
                .andExpect(status().isForbidden());

        // 7. Complete CareTask for day1 -> binds steps to CareLog WITHOUT auto-completing step 3,
        // prevents duplicate CareLog, and creates fresh PENDING steps for day2!
        CareLogDto logDto = careTaskService.completeTask(member.getId(), task.id(), day1, "Hoàn thành ca sáng");
        CareLog persistedLog = careLogRepository.findById(logDto.id()).orElseThrow();
        assertThat(persistedLog.getStepsSummarySnapshot())
                .contains("Hoàn thành 1/3 bước")
                .contains("bỏ qua 1 bước")
                .contains("chưa tick 1 bước");

        List<CareTaskStep> day1Steps = stepRepository.findByCareLogIdIn(List.of(persistedLog.getId()));
        assertThat(day1Steps).hasSize(3);
        assertThat(day1Steps).filteredOn(s -> s.getId().equals(step3Id))
                .first()
                .extracting(CareTaskStep::getStatus)
                .isEqualTo(CareTaskStepStatus.PENDING); // NOT auto-completed!

        // Repeated completeTask for day1 -> rejected, no duplicate CareLog
        assertThatThrownBy(() -> careTaskService.completeTask(member.getId(), task.id(), day1, "Gửi trùng"))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(careLogRepository.findByCareTaskIdWithDetails(task.id())).hasSize(1);

        // Next recurring occurrence (day1 + 1) has fresh PENDING steps from templates (not day1's ad-hoc/completed ones)
        CareTaskChecklistResponse day2Checklist = stepService.getChecklist(owner.getId(), household.getId(), task.id());
        assertThat(day2Checklist.occurrenceDate()).isEqualTo(day1.plusDays(1));
        assertThat(day2Checklist.totalSteps()).isEqualTo(2);
        assertThat(day2Checklist.pendingSteps()).isEqualTo(2);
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

    private CareTaskStepTemplate createTemplate(
            CareTaskCatalog cat,
            int order,
            String title,
            String instructions,
            int mins,
            boolean requirePhoto
    ) {
        CareTaskStepTemplate t = new CareTaskStepTemplate();
        t.setCatalog(cat);
        t.setStepOrder(order);
        t.setTitle(title);
        t.setInstructions(instructions);
        t.setEstimatedMinutes(mins);
        t.setRequirePhoto(requirePhoto);
        return templateRepository.saveAndFlush(t);
    }
}
