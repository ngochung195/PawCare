package com.pawcare.dashboard;

import com.pawcare.care.entity.CareTask;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.entity.CareTaskType;
import com.pawcare.care.entity.RecurrenceType;
import com.pawcare.care.entity.TaskPriority;
import com.pawcare.care.repository.CareTaskRepository;
import com.pawcare.dashboard.dto.DashboardDto;
import com.pawcare.expense.entity.Expense;
import com.pawcare.expense.entity.ExpenseCategory;
import com.pawcare.expense.entity.ExpenseStatus;
import com.pawcare.expense.repository.ExpenseRepository;
import com.pawcare.health.entity.HealthRecord;
import com.pawcare.health.entity.HealthRecordStatus;
import com.pawcare.health.entity.HealthRecordType;
import com.pawcare.health.entity.HealthSourceType;
import com.pawcare.health.entity.Vaccination;
import com.pawcare.health.repository.HealthRecordRepository;
import com.pawcare.health.repository.VaccinationRepository;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.household.repository.HouseholdMemberRepository;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.notification.entity.Notification;
import com.pawcare.notification.entity.NotificationStatus;
import com.pawcare.notification.entity.ReminderSourceType;
import com.pawcare.notification.repository.NotificationRepository;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DashboardIntegrationTest {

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
    private HealthRecordRepository healthRecordRepository;
    @Autowired
    private VaccinationRepository vaccinationRepository;
    @Autowired
    private CareTaskRepository careTaskRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private ExpenseRepository expenseRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User multiUser;
    private User onlyAUser;
    private User adminOutsider;
    private Household hhA;
    private Household hhB;

    @BeforeEach
    void setUp() {
        multiUser = createUser("multi@dash.test", "Người Hai Nhà", SystemRole.USER);
        onlyAUser = createUser("onlyA@dash.test", "Chỉ Nhà A", SystemRole.USER);
        adminOutsider = createUser("admin@dash.test", "Quản Trị Ngoài", SystemRole.ADMIN);

        hhA = createHousehold("Nhà A Dashboard", multiUser);
        hhB = createHousehold("Nhà B Dashboard", multiUser);

        addMember(hhA, multiUser, HouseholdRole.OWNER);
        addMember(hhA, onlyAUser, HouseholdRole.MEMBER);
        addMember(hhB, multiUser, HouseholdRole.OWNER);

        Pet petA = createPet(hhA, "Kẹo Nhà A", PetSpecies.DOG);
        Pet petB = createPet(hhB, "Bông Nhà B", PetSpecies.HAMSTER);

        // Health + Vaccination in A
        HealthRecord hrA = new HealthRecord();
        hrA.setHousehold(hhA);
        hrA.setPet(petA);
        hrA.setRecordType(HealthRecordType.VET_VISIT);
        hrA.setTitle("Khám sức khỏe A");
        hrA.setDescription("Ổn định");
        hrA.setSourceType(HealthSourceType.VET_CLINIC);
        hrA.setVisitDate(LocalDate.now().minusDays(2));
        hrA.setRecordedAt(Instant.now());
        hrA.setStatus(HealthRecordStatus.ACTIVE);
        hrA.setCreatedBy(multiUser);
        healthRecordRepository.save(hrA);

        Vaccination vacA = new Vaccination();
        vacA.setHousehold(hhA);
        vacA.setPet(petA);
        vacA.setVaccineName("Vắc-xin 7 bệnh");
        vacA.setVaccinatedDate(LocalDate.now().minusDays(350));
        vacA.setNextDueDate(LocalDate.now().plusDays(10));
        vacA.setSourceType(HealthSourceType.VET_CLINIC);
        vacA.setStatus(HealthRecordStatus.ACTIVE);
        vacA.setCreatedBy(multiUser);
        vaccinationRepository.save(vacA);

        // Today task in A
        CareTask taskA = new CareTask();
        taskA.setHousehold(hhA);
        taskA.setPet(petA);
        taskA.setTitle("Cho ăn sáng A");
        taskA.setTaskType(CareTaskType.FEEDING);
        taskA.setPriority(TaskPriority.HIGH);
        taskA.setRecurrenceType(RecurrenceType.DAILY);
        taskA.setRecurrenceInterval(1);
        taskA.setStartDate(LocalDate.now());
        taskA.setNextOccurrenceDate(LocalDate.now());
        taskA.setScheduledTime(LocalTime.of(8, 0));
        taskA.setStatus(CareTaskStatus.PENDING);
        taskA.setCreatedBy(multiUser);
        careTaskRepository.save(taskA);

        // Unread notification in A
        Notification notifA = new Notification();
        notifA.setUser(multiUser);
        notifA.setHousehold(hhA);
        notifA.setType(ReminderSourceType.VACCINATION);
        notifA.setTitle("Thông báo Nhà A");
        notifA.setMessage("Sắp tiêm nhắc");
        notifA.setDedupKey("DASH:NOTIF:A");
        notifA.setStatus(NotificationStatus.UNREAD);
        notificationRepository.save(notifA);

        // Expenses in A (300,000) vs B (999,000)
        createExpense(hhA, petA, multiUser, new BigDecimal("300000.00"), "Hạt Nhà A");
        createExpense(hhB, petB, multiUser, new BigDecimal("999000.00"), "Lót chuồng Nhà B");
    }

    @Test
    void dashboardIsolatesDataStrictlyBySelectedHouseholdWhenSwitching() throws Exception {
        // Select Household A
        MvcResult resA = mockMvc.perform(get("/dashboard")
                        .param("householdId", hhA.getId().toString())
                        .with(user(new CustomUserDetails(multiUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("dashboard/index"))
                .andReturn();

        DashboardDto dtoA = (DashboardDto) resA.getModelAndView().getModel().get("dashboard");
        assertThat(dtoA.household().id()).isEqualTo(hhA.getId());
        assertThat(dtoA.totalPets()).isEqualTo(1);
        assertThat(dtoA.pets().get(0).name()).isEqualTo("Kẹo Nhà A");
        assertThat(dtoA.todayTasks()).hasSize(1);
        assertThat(dtoA.recentHealthRecords()).hasSize(1);
        assertThat(dtoA.upcomingVaccinations()).hasSize(1);
        assertThat(dtoA.unreadNotificationCount()).isEqualTo(1L);
        assertThat(dtoA.monthlyExpenseStats().monthlyTotal()).isEqualByComparingTo("300000.00");

        // Switch to Household B -> must show ONLY Household B data (zero leakage from A)
        MvcResult resB = mockMvc.perform(get("/dashboard")
                        .param("householdId", hhB.getId().toString())
                        .with(user(new CustomUserDetails(multiUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("dashboard/index"))
                .andReturn();

        DashboardDto dtoB = (DashboardDto) resB.getModelAndView().getModel().get("dashboard");
        assertThat(dtoB.household().id()).isEqualTo(hhB.getId());
        assertThat(dtoB.totalPets()).isEqualTo(1);
        assertThat(dtoB.pets().get(0).name()).isEqualTo("Bông Nhà B");
        assertThat(dtoB.todayTasks()).isEmpty();
        assertThat(dtoB.recentHealthRecords()).isEmpty();
        assertThat(dtoB.upcomingVaccinations()).isEmpty();
        assertThat(dtoB.unreadNotificationCount()).isZero();
        assertThat(dtoB.monthlyExpenseStats().monthlyTotal()).isEqualByComparingTo("999000.00");
    }

    @Test
    void outsiderAndAdminOutsideHouseholdCannotViewOtherHouseholdsDashboard() throws Exception {
        mockMvc.perform(get("/dashboard")
                        .param("householdId", hhB.getId().toString())
                        .with(user(new CustomUserDetails(onlyAUser))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/dashboard")
                        .param("householdId", hhA.getId().toString())
                        .with(user(new CustomUserDetails(adminOutsider))))
                .andExpect(status().isForbidden());
    }

    @Test
    void fullCrossModuleNavigationSmokeTest() throws Exception {
        for (String url : new String[]{
                "/dashboard", "/pets", "/care", "/care/weekly", "/care/tasks", "/care/logs",
                "/expenses", "/expenses/statistics", "/notifications", "/reminders", "/households"
        }) {
            mockMvc.perform(get(url).with(user(new CustomUserDetails(multiUser))))
                    .andExpect(status().isOk());
        }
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

    private void createExpense(Household hh, Pet pet, User recorder, BigDecimal amount, String desc) {
        Expense e = new Expense();
        e.setHousehold(hh);
        e.setPet(pet);
        e.setCategory(ExpenseCategory.FOOD);
        e.setAmount(amount);
        e.setExpenseDate(LocalDate.now());
        e.setDescription(desc);
        e.setRecordedBy(recorder);
        e.setStatus(ExpenseStatus.ACTIVE);
        expenseRepository.save(e);
    }
}
