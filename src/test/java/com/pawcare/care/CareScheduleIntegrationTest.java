package com.pawcare.care;

import com.pawcare.care.entity.CareLog;
import com.pawcare.care.entity.CareTask;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.entity.CareTaskType;
import com.pawcare.care.entity.RecurrenceType;
import com.pawcare.care.entity.TaskPriority;
import com.pawcare.care.repository.CareLogRepository;
import com.pawcare.care.repository.CareTaskRepository;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.household.repository.HouseholdMemberRepository;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetGender;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.repository.PetRepository;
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

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CareScheduleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private HouseholdRepository householdRepository;
    @Autowired
    private HouseholdMemberRepository memberRepository;
    @Autowired
    private PetRepository petRepository;
    @Autowired
    private CareTaskRepository careTaskRepository;
    @Autowired
    private CareLogRepository careLogRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User ownerA;
    private User memberA;
    private User ownerB;
    private User adminOutsider;
    private Household hhA;
    private Household hhB;
    private Pet petA;
    private CareTask dailyTaskByOwner;
    private CareTask oneTimeTaskByOwner;

    @BeforeEach
    void setUp() {
        ownerA = createUser("ownerA@care.test", "Chủ Hộ A", SystemRole.USER);
        memberA = createUser("memberA@care.test", "Thành Viên A", SystemRole.USER);
        ownerB = createUser("ownerB@care.test", "Chủ Hộ B", SystemRole.USER);
        adminOutsider = createUser("admin@care.test", "Quản Trị", SystemRole.ADMIN);

        hhA = createHousehold("Gia đình A", ownerA);
        hhB = createHousehold("Gia đình B", ownerB);

        addMember(hhA, ownerA, HouseholdRole.OWNER);
        addMember(hhA, memberA, HouseholdRole.MEMBER);
        addMember(hhB, ownerB, HouseholdRole.OWNER);

        petA = createPet(hhA, "Milo", PetSpecies.DOG);

        dailyTaskByOwner = createTask(hhA, petA, ownerA, memberA,
                "Cho ăn sáng", CareTaskType.FEEDING, RecurrenceType.DAILY, 1, LocalDate.now());
        oneTimeTaskByOwner = createTask(hhA, petA, ownerA, ownerA,
                "Đưa đi tỉa lông", CareTaskType.GROOMING, RecurrenceType.NONE, 1, LocalDate.now());
    }

    @Test
    void householdMemberCanRenderAllCareViewsWithoutTemplateError() throws Exception {
        mockMvc.perform(get("/care").with(user(new CustomUserDetails(memberA))))
                .andExpect(status().isOk())
                .andExpect(view().name("care/schedule"));

        mockMvc.perform(get("/care/weekly").with(user(new CustomUserDetails(memberA))))
                .andExpect(status().isOk())
                .andExpect(view().name("care/weekly"));

        mockMvc.perform(get("/care/tasks").with(user(new CustomUserDetails(memberA))))
                .andExpect(status().isOk())
                .andExpect(view().name("care/tasks"));

        mockMvc.perform(get("/care/tasks/new").with(user(new CustomUserDetails(memberA))))
                .andExpect(status().isOk())
                .andExpect(view().name("care/task-form"));

        mockMvc.perform(get("/care/tasks/" + dailyTaskByOwner.getId()).with(user(new CustomUserDetails(memberA))))
                .andExpect(status().isOk())
                .andExpect(view().name("care/task-detail"));

        mockMvc.perform(get("/care/logs").with(user(new CustomUserDetails(memberA))))
                .andExpect(status().isOk())
                .andExpect(view().name("care/logs"));
    }

    @Test
    void completingOneTimeTaskCreatesSingleCareLogAndRejectsDuplicateSubmit() throws Exception {
        LocalDate dueDate = oneTimeTaskByOwner.getNextOccurrenceDate();

        // First completion succeeds -> creates 1 CareLog & marks task COMPLETED
        mockMvc.perform(post("/care/tasks/" + oneTimeTaskByOwner.getId() + "/complete")
                        .with(user(new CustomUserDetails(memberA)))
                        .with(csrf())
                        .param("occurrenceDate", dueDate.toString())
                        .param("notes", "Đã tỉa lông gọn gàng"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));

        CareTask reloaded = careTaskRepository.findById(oneTimeTaskByOwner.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(CareTaskStatus.COMPLETED);
        assertThat(reloaded.getNextOccurrenceDate()).isNull();

        List<CareLog> logsAfterFirst = careLogRepository.findByCareTaskIdWithDetails(oneTimeTaskByOwner.getId());
        assertThat(logsAfterFirst).hasSize(1);
        assertThat(logsAfterFirst.get(0).getPerformedBy().getId()).isEqualTo(memberA.getId());
        assertThat(logsAfterFirst.get(0).getNotes()).isEqualTo("Đã tỉa lông gọn gàng");

        // Second (duplicate) submit must NOT create another CareLog
        mockMvc.perform(post("/care/tasks/" + oneTimeTaskByOwner.getId() + "/complete")
                        .with(user(new CustomUserDetails(memberA)))
                        .with(csrf())
                        .param("occurrenceDate", dueDate.toString())
                        .param("notes", "Submit lặp"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("errorMessage"));

        assertThat(careLogRepository.findByCareTaskIdWithDetails(oneTimeTaskByOwner.getId())).hasSize(1);
    }

    @Test
    void recurringTaskAdvancesNextOccurrenceAndPreservesAllPreviousCareLogs() throws Exception {
        LocalDate day1 = dailyTaskByOwner.getNextOccurrenceDate();
        LocalDate day2 = day1.plusDays(1);

        // Complete day 1
        mockMvc.perform(post("/care/tasks/" + dailyTaskByOwner.getId() + "/complete")
                        .with(user(new CustomUserDetails(memberA)))
                        .with(csrf())
                        .param("occurrenceDate", day1.toString())
                        .param("notes", "Ngày 1 ăn hết"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));

        CareTask afterDay1 = careTaskRepository.findById(dailyTaskByOwner.getId()).orElseThrow();
        assertThat(afterDay1.getStatus()).isEqualTo(CareTaskStatus.PENDING);
        assertThat(afterDay1.getNextOccurrenceDate()).isEqualTo(day2);

        // Duplicate submit for day 1 is rejected and does NOT overwrite or duplicate
        mockMvc.perform(post("/care/tasks/" + dailyTaskByOwner.getId() + "/complete")
                        .with(user(new CustomUserDetails(memberA)))
                        .with(csrf())
                        .param("occurrenceDate", day1.toString())
                        .param("notes", "Bấm nhầm lần 2"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("errorMessage"));
        assertThat(careLogRepository.findByCareTaskIdWithDetails(dailyTaskByOwner.getId())).hasSize(1);

        // Complete day 2 -> creates a second CareLog, preserving day 1 history
        mockMvc.perform(post("/care/tasks/" + dailyTaskByOwner.getId() + "/complete")
                        .with(user(new CustomUserDetails(ownerA)))
                        .with(csrf())
                        .param("occurrenceDate", day2.toString())
                        .param("notes", "Ngày 2 ăn ngon"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));

        CareTask afterDay2 = careTaskRepository.findById(dailyTaskByOwner.getId()).orElseThrow();
        assertThat(afterDay2.getNextOccurrenceDate()).isEqualTo(day2.plusDays(1));

        List<CareLog> allLogs = careLogRepository.findByCareTaskIdWithDetails(dailyTaskByOwner.getId());
        assertThat(allLogs).hasSize(2);
        assertThat(allLogs).extracting(CareLog::getNotes)
                .containsExactlyInAnyOrder("Ngày 1 ăn hết", "Ngày 2 ăn ngon");
    }

    @Test
    void cancelledTaskStopsGeneratingNextOccurrenceAndCannotBeCompleted() throws Exception {
        mockMvc.perform(post("/care/tasks/" + dailyTaskByOwner.getId() + "/cancel")
                        .with(user(new CustomUserDetails(ownerA)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));

        CareTask cancelled = careTaskRepository.findById(dailyTaskByOwner.getId()).orElseThrow();
        assertThat(cancelled.getStatus()).isEqualTo(CareTaskStatus.CANCELLED);
        assertThat(cancelled.getNextOccurrenceDate()).isNull();

        // Attempting to complete a cancelled task is rejected and creates 0 CareLogs
        mockMvc.perform(post("/care/tasks/" + dailyTaskByOwner.getId() + "/complete")
                        .with(user(new CustomUserDetails(ownerA)))
                        .with(csrf())
                        .param("occurrenceDate", LocalDate.now().toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("errorMessage"));

        assertThat(careLogRepository.findByCareTaskIdWithDetails(dailyTaskByOwner.getId())).isEmpty();
    }

    @Test
    void memberCannotEditAssignOrCancelOwnersTaskAndOutsidersAreForbidden() throws Exception {
        // Member cannot edit Owner's task
        mockMvc.perform(get("/care/tasks/" + dailyTaskByOwner.getId() + "/edit")
                        .with(user(new CustomUserDetails(memberA))))
                .andExpect(status().isForbidden());

        // Member cannot assign Owner's task
        mockMvc.perform(post("/care/tasks/" + dailyTaskByOwner.getId() + "/assign")
                        .with(user(new CustomUserDetails(memberA)))
                        .with(csrf())
                        .param("assignedToUserId", ownerA.getId().toString()))
                .andExpect(status().isForbidden());

        // Member cannot cancel Owner's task
        mockMvc.perform(post("/care/tasks/" + dailyTaskByOwner.getId() + "/cancel")
                        .with(user(new CustomUserDetails(memberA)))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        // Outsider from Household B cannot view or complete Household A's task
        mockMvc.perform(get("/care/tasks/" + dailyTaskByOwner.getId())
                        .with(user(new CustomUserDetails(ownerB))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/care/tasks/" + dailyTaskByOwner.getId() + "/complete")
                        .with(user(new CustomUserDetails(ownerB)))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        // Admin outside Household A cannot access Household A's task
        mockMvc.perform(get("/care/tasks/" + dailyTaskByOwner.getId())
                        .with(user(new CustomUserDetails(adminOutsider))))
                .andExpect(status().isForbidden());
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

    private Household createHousehold(String name, User creator) {
        Household hh = new Household();
        hh.setName(name);
        hh.setStatus(HouseholdStatus.ACTIVE);
        hh.setCreatedBy(creator);
        return householdRepository.save(hh);
    }

    private void addMember(Household hh, User u, HouseholdRole role) {
        HouseholdMember m = new HouseholdMember();
        m.setHousehold(hh);
        m.setUser(u);
        m.setRole(role);
        m.setStatus(MemberStatus.ACTIVE);
        m.setJoinedAt(Instant.now());
        memberRepository.save(m);
    }

    private Pet createPet(Household hh, String name, PetSpecies species) {
        Pet p = new Pet();
        p.setHousehold(hh);
        p.setName(name);
        p.setSpecies(species);
        p.setGender(PetGender.MALE);
        p.setStatus(PetStatus.ACTIVE);
        return petRepository.save(p);
    }

    private CareTask createTask(
            Household hh,
            Pet pet,
            User creator,
            User assignee,
            String title,
            CareTaskType type,
            RecurrenceType recurrence,
            int interval,
            LocalDate startDate
    ) {
        CareTask t = new CareTask();
        t.setHousehold(hh);
        t.setPet(pet);
        t.setTitle(title);
        t.setTaskType(type);
        t.setPriority(TaskPriority.MEDIUM);
        t.setRecurrenceType(recurrence);
        t.setRecurrenceInterval(interval);
        t.setStartDate(startDate);
        t.setNextOccurrenceDate(startDate);
        t.setScheduledTime(LocalTime.of(8, 0));
        t.setAssignedTo(assignee);
        t.setStatus(CareTaskStatus.PENDING);
        t.setCreatedBy(creator);
        return careTaskRepository.save(t);
    }
}
