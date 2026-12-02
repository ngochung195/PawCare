package com.pawcare.admin;

import com.pawcare.admin.dto.AdminDashboardDto;
import com.pawcare.care.entity.CareTask;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.entity.CareTaskType;
import com.pawcare.care.entity.RecurrenceType;
import com.pawcare.care.entity.TaskPriority;
import com.pawcare.care.repository.CareTaskRepository;
import com.pawcare.expense.entity.Expense;
import com.pawcare.expense.entity.ExpenseCategory;
import com.pawcare.expense.entity.ExpenseStatus;
import com.pawcare.expense.repository.ExpenseRepository;
import com.pawcare.health.entity.HealthRecord;
import com.pawcare.health.entity.HealthRecordStatus;
import com.pawcare.health.entity.HealthRecordType;
import com.pawcare.health.entity.HealthSourceType;
import com.pawcare.health.repository.HealthRecordRepository;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdStatus;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminDashboardIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private HouseholdRepository householdRepository;
    @Autowired
    private PetRepository petRepository;
    @Autowired
    private CareTaskRepository careTaskRepository;
    @Autowired
    private HealthRecordRepository healthRecordRepository;
    @Autowired
    private ExpenseRepository expenseRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User adminUser;
    private User activeUser;
    private User lockedUser;

    @BeforeEach
    void setUp() {
        adminUser = createUser("admin-dash@test.local", "Quản Trị", SystemRole.ADMIN, UserStatus.ACTIVE);
        activeUser = createUser("active-dash@test.local", "Người Dùng A", SystemRole.USER, UserStatus.ACTIVE);
        lockedUser = createUser("locked-dash@test.local", "Người Dùng Khóa", SystemRole.USER, UserStatus.LOCKED);

        Household hh = new Household();
        hh.setName("Nhà Thống Kê");
        hh.setStatus(HouseholdStatus.ACTIVE);
        hh.setCreatedBy(activeUser);
        hh = householdRepository.save(hh);

        Pet dog = new Pet();
        dog.setHousehold(hh);
        dog.setName("Kẹo");
        dog.setSpecies(PetSpecies.DOG);
        dog.setGender(PetGender.MALE);
        dog.setStatus(PetStatus.ACTIVE);
        dog = petRepository.save(dog);

        CareTask task = new CareTask();
        task.setHousehold(hh);
        task.setPet(dog);
        task.setTitle("Cho ăn sáng");
        task.setTaskType(CareTaskType.FEEDING);
        task.setPriority(TaskPriority.HIGH);
        task.setRecurrenceType(RecurrenceType.DAILY);
        task.setRecurrenceInterval(1);
        task.setStartDate(LocalDate.now());
        task.setNextOccurrenceDate(LocalDate.now());
        task.setScheduledTime(LocalTime.of(8, 0));
        task.setStatus(CareTaskStatus.PENDING);
        task.setCreatedBy(activeUser);
        careTaskRepository.save(task);

        HealthRecord hr = new HealthRecord();
        hr.setHousehold(hh);
        hr.setPet(dog);
        hr.setRecordType(HealthRecordType.ALLERGY);
        hr.setTitle("Bí mật dị ứng riêng tư");
        hr.setDescription("PRIVATE_MEDICAL_SECRET_DO_NOT_LEAK");
        hr.setSourceType(HealthSourceType.OWNER);
        hr.setVisitDate(LocalDate.now());
        hr.setRecordedAt(Instant.now());
        hr.setStatus(HealthRecordStatus.ACTIVE);
        hr.setCreatedBy(activeUser);
        healthRecordRepository.save(hr);

        Expense exp = new Expense();
        exp.setHousehold(hh);
        exp.setPet(dog);
        exp.setCategory(ExpenseCategory.FOOD);
        exp.setAmount(new BigDecimal("450000.00"));
        exp.setExpenseDate(LocalDate.now());
        exp.setDescription("Mua hạt");
        exp.setRecordedBy(activeUser);
        exp.setStatus(ExpenseStatus.ACTIVE);
        expenseRepository.save(exp);
    }

    @Test
    void adminDashboardAggregatesRealDatabaseMetricsAndDoesNotLeakPrivateHealthContent() throws Exception {
        MvcResult result = mockMvc.perform(get("/admin")
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/dashboard"))
                .andExpect(content().string(not(containsString("PRIVATE_MEDICAL_SECRET_DO_NOT_LEAK"))))
                .andReturn();

        AdminDashboardDto stats = (AdminDashboardDto) result.getModelAndView().getModel().get("stats");
        assertThat(stats.totalUsers()).isEqualTo(3L);
        assertThat(stats.activeUsers()).isEqualTo(2L);
        assertThat(stats.lockedUsers()).isEqualTo(1L);
        assertThat(stats.totalHouseholds()).isEqualTo(1L);
        assertThat(stats.totalPets()).isEqualTo(1L);
        assertThat(stats.totalCareTasks()).isEqualTo(1L);
        assertThat(stats.totalHealthRecords()).isEqualTo(1L);
        assertThat(stats.totalExpenseAmount()).isEqualByComparingTo("450000.00");
        assertThat(stats.speciesDistribution()).hasSize(1);
        assertThat(stats.speciesDistribution().get(0).label()).isEqualTo("Chó");
    }

    @Test
    void adminDashboardHandlesYearWithNoDataGracefully() throws Exception {
        MvcResult result = mockMvc.perform(get("/admin")
                        .param("year", "2020")
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/dashboard"))
                .andReturn();

        AdminDashboardDto stats = (AdminDashboardDto) result.getModelAndView().getModel().get("stats");
        assertThat(stats.selectedYear()).isEqualTo(2020);
        assertThat(stats.hasMonthlyTrendData()).isFalse();
    }

    @Test
    void normalUserCannotAccessAdminDashboard() throws Exception {
        mockMvc.perform(get("/admin")
                        .with(user(new CustomUserDetails(activeUser))))
                .andExpect(status().isForbidden());
    }

    private User createUser(String email, String fullName, SystemRole role, UserStatus status) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Password123!"));
        u.setFullName(fullName);
        u.setRole(role);
        u.setStatus(status);
        return userRepository.save(u);
    }
}
