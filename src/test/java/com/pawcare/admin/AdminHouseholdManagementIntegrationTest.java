package com.pawcare.admin;

import com.pawcare.admin.dto.AdminHouseholdDetailDto;
import com.pawcare.admin.dto.AdminHouseholdListItemDto;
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
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.HouseholdStatus;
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
import org.springframework.data.domain.Page;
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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminHouseholdManagementIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private HouseholdRepository householdRepository;
    @Autowired
    private HouseholdMemberRepository householdMemberRepository;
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
    private User ownerOne;
    private User memberOne;
    private User ownerTwo;

    private Household householdAlpha;
    private Household householdBeta;
    private Household householdLocked;

    @BeforeEach
    void setUp() {
        adminUser = createUser("admin-hh@test.local", "Quản Trị Hộ", SystemRole.ADMIN, UserStatus.ACTIVE);
        ownerOne = createUser("owner1-hh@test.local", "Nguyễn Chủ Hộ Một", SystemRole.USER, UserStatus.ACTIVE);
        memberOne = createUser("member1-hh@test.local", "Lê Thành Viên", SystemRole.USER, UserStatus.ACTIVE);
        ownerTwo = createUser("owner2-hh@test.local", "Trần Chủ Hộ Hai", SystemRole.USER, UserStatus.ACTIVE);

        householdAlpha = createHousehold("Cozy Alpha House", HouseholdStatus.ACTIVE, ownerOne);
        addMember(householdAlpha, ownerOne, HouseholdRole.OWNER);
        addMember(householdAlpha, memberOne, HouseholdRole.MEMBER);

        Pet dog = createPet(householdAlpha, "Kẹo", PetSpecies.DOG, "Pomeranian", PetGender.MALE);
        createPet(householdAlpha, "Mimi", PetSpecies.CAT, "Anh lông ngắn", PetGender.FEMALE);

        CareTask task = new CareTask();
        task.setHousehold(householdAlpha);
        task.setPet(dog);
        task.setTitle("Cho ăn tối");
        task.setTaskType(CareTaskType.FEEDING);
        task.setPriority(TaskPriority.MEDIUM);
        task.setRecurrenceType(RecurrenceType.DAILY);
        task.setRecurrenceInterval(1);
        task.setStartDate(LocalDate.now());
        task.setNextOccurrenceDate(LocalDate.now());
        task.setScheduledTime(LocalTime.of(19, 0));
        task.setStatus(CareTaskStatus.PENDING);
        task.setCreatedBy(ownerOne);
        careTaskRepository.save(task);

        HealthRecord hr = new HealthRecord();
        hr.setHousehold(householdAlpha);
        hr.setPet(dog);
        hr.setRecordType(HealthRecordType.ALLERGY);
        hr.setTitle("PRIVATE_HEALTH_TITLE_NEVER_SHOW");
        hr.setDescription("PRIVATE_HEALTH_NOTES_NEVER_SHOW");
        hr.setSourceType(HealthSourceType.OWNER);
        hr.setVisitDate(LocalDate.now());
        hr.setRecordedAt(Instant.now());
        hr.setStatus(HealthRecordStatus.ACTIVE);
        hr.setCreatedBy(ownerOne);
        healthRecordRepository.save(hr);

        Expense expense = new Expense();
        expense.setHousehold(householdAlpha);
        expense.setPet(dog);
        expense.setCategory(ExpenseCategory.FOOD);
        expense.setAmount(new BigDecimal("320000.00"));
        expense.setExpenseDate(LocalDate.now());
        expense.setDescription("PRIVATE_EXPENSE_DESC_NEVER_SHOW");
        expense.setRecordedBy(ownerOne);
        expense.setStatus(ExpenseStatus.ACTIVE);
        expenseRepository.save(expense);

        householdBeta = createHousehold("Gia Đình Beta", HouseholdStatus.ACTIVE, ownerTwo);
        addMember(householdBeta, ownerTwo, HouseholdRole.OWNER);

        householdLocked = createHousehold("Hộ Đã Khóa Gamma", HouseholdStatus.LOCKED, ownerTwo);
        addMember(householdLocked, ownerTwo, HouseholdRole.OWNER);
    }

    @Test
    @SuppressWarnings("unchecked")
    void adminCanListSearchFilterSortAndPaginateHouseholds() throws Exception {
        // List all paginated (size=2 across 3 households -> 2 pages)
        MvcResult page0Result = mockMvc.perform(get("/admin/households")
                        .param("sort", "id_asc")
                        .param("page", "0")
                        .param("size", "2")
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/households"))
                .andReturn();

        Page<AdminHouseholdListItemDto> page0 =
                (Page<AdminHouseholdListItemDto>) page0Result.getModelAndView().getModel().get("householdsPage");
        assertThat(page0.getTotalElements()).isEqualTo(3L);
        assertThat(page0.getTotalPages()).isEqualTo(2);
        assertThat(page0.getContent()).hasSize(2);

        AdminHouseholdListItemDto alphaDto = page0.getContent().get(0);
        assertThat(alphaDto.name()).isEqualTo("Cozy Alpha House");
        assertThat(alphaDto.ownerEmail()).isEqualTo("owner1-hh@test.local");
        assertThat(alphaDto.memberCount()).isEqualTo(2L);
        assertThat(alphaDto.petCount()).isEqualTo(2L);

        // Search by name
        MvcResult searchResult = mockMvc.perform(get("/admin/households")
                        .param("q", "Alpha")
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andReturn();

        Page<AdminHouseholdListItemDto> searchPage =
                (Page<AdminHouseholdListItemDto>) searchResult.getModelAndView().getModel().get("householdsPage");
        assertThat(searchPage.getTotalElements()).isEqualTo(1L);
        assertThat(searchPage.getContent().get(0).id()).isEqualTo(householdAlpha.getId());

        // Filter by Owner + Status
        MvcResult filterResult = mockMvc.perform(get("/admin/households")
                        .param("ownerId", String.valueOf(ownerTwo.getId()))
                        .param("status", "LOCKED")
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andReturn();

        Page<AdminHouseholdListItemDto> filterPage =
                (Page<AdminHouseholdListItemDto>) filterResult.getModelAndView().getModel().get("householdsPage");
        assertThat(filterPage.getTotalElements()).isEqualTo(1L);
        assertThat(filterPage.getContent().get(0).id()).isEqualTo(householdLocked.getId());
    }

    @Test
    void adminCanViewHouseholdDetailWithLinkedMembersPetsAndAggregatesWithoutPrivateHealthContent() throws Exception {
        MvcResult result = mockMvc.perform(get("/admin/households/{id}", householdAlpha.getId())
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/household-detail"))
                .andExpect(content().string(containsString("Cozy Alpha House")))
                .andExpect(content().string(containsString("Nguyễn Chủ Hộ Một")))
                .andExpect(content().string(containsString("Lê Thành Viên")))
                .andExpect(content().string(containsString("Kẹo")))
                .andExpect(content().string(containsString("Mimi")))
                .andExpect(content().string(not(containsString("PRIVATE_HEALTH_TITLE_NEVER_SHOW"))))
                .andExpect(content().string(not(containsString("PRIVATE_HEALTH_NOTES_NEVER_SHOW"))))
                .andExpect(content().string(not(containsString("PRIVATE_EXPENSE_DESC_NEVER_SHOW"))))
                .andReturn();

        AdminHouseholdDetailDto detail =
                (AdminHouseholdDetailDto) result.getModelAndView().getModel().get("household");
        assertThat(detail.id()).isEqualTo(householdAlpha.getId());
        assertThat(detail.ownerId()).isEqualTo(ownerOne.getId());
        assertThat(detail.members()).hasSize(2);
        assertThat(detail.pets()).hasSize(2);
        assertThat(detail.totalCareTasks()).isEqualTo(1L);
        assertThat(detail.totalHealthRecords()).isEqualTo(1L);
        assertThat(detail.totalExpensesCount()).isEqualTo(1L);
        assertThat(detail.totalExpenseAmount()).isEqualByComparingTo("320000.00");
    }

    @Test
    void nonexistentHouseholdReturnsNotFound() throws Exception {
        mockMvc.perform(get("/admin/households/{id}", 999999L)
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isNotFound());
    }

    @Test
    void normalUserCannotAccessAdminHouseholdsAndUserDashboardRemainsWorking() throws Exception {
        mockMvc.perform(get("/admin/households")
                        .with(user(new CustomUserDetails(ownerOne))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/admin/households/{id}", householdAlpha.getId())
                        .with(user(new CustomUserDetails(ownerOne))))
                .andExpect(status().isForbidden());

        // User Dashboard continues to work normally
        mockMvc.perform(get("/dashboard")
                        .with(user(new CustomUserDetails(ownerOne))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Cozy Alpha House")));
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

    private Household createHousehold(String name, HouseholdStatus status, User creator) {
        Household h = new Household();
        h.setName(name);
        h.setStatus(status);
        h.setCreatedBy(creator);
        return householdRepository.save(h);
    }

    private void addMember(Household household, User user, HouseholdRole role) {
        HouseholdMember hm = new HouseholdMember();
        hm.setHousehold(household);
        hm.setUser(user);
        hm.setRole(role);
        householdMemberRepository.save(hm);
    }

    private Pet createPet(Household household, String name, PetSpecies species, String breed, PetGender gender) {
        Pet p = new Pet();
        p.setHousehold(household);
        p.setName(name);
        p.setSpecies(species);
        p.setBreed(breed);
        p.setGender(gender);
        p.setStatus(PetStatus.ACTIVE);
        return petRepository.save(p);
    }
}
