package com.pawcare.expense;

import com.pawcare.expense.dto.MonthlyExpenseStatsDto;
import com.pawcare.expense.entity.Expense;
import com.pawcare.expense.entity.ExpenseCategory;
import com.pawcare.expense.entity.ExpenseStatus;
import com.pawcare.expense.repository.ExpenseRepository;
import com.pawcare.expense.service.ExpenseService;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ExpenseIntegrationTest {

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
    private ExpenseRepository expenseRepository;
    @Autowired
    private ExpenseService expenseService;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User ownerA;
    private User memberA;
    private User ownerB;
    private User adminOutsider;
    private Household hhA;
    private Household hhB;
    private Pet petA;
    private Pet petB;
    private Expense expenseInA;

    @BeforeEach
    void setUp() {
        ownerA = createUser("ownerA@exp.test", "Chủ Hộ A", SystemRole.USER);
        memberA = createUser("memberA@exp.test", "Thành Viên A", SystemRole.USER);
        ownerB = createUser("ownerB@exp.test", "Chủ Hộ B", SystemRole.USER);
        adminOutsider = createUser("admin@exp.test", "Quản Trị", SystemRole.ADMIN);

        hhA = createHousehold("Nhà A", ownerA);
        hhB = createHousehold("Nhà B", ownerB);

        addMember(hhA, ownerA, HouseholdRole.OWNER);
        addMember(hhA, memberA, HouseholdRole.MEMBER);
        addMember(hhB, ownerB, HouseholdRole.OWNER);

        petA = createPet(hhA, "Kẹo", PetSpecies.DOG);
        petB = createPet(hhB, "Luna", PetSpecies.CAT);

        expenseInA = new Expense();
        expenseInA.setHousehold(hhA);
        expenseInA.setPet(petA);
        expenseInA.setCategory(ExpenseCategory.FOOD);
        expenseInA.setAmount(new BigDecimal("200000.00"));
        expenseInA.setExpenseDate(LocalDate.now());
        expenseInA.setDescription("Mua hạt cá hồi");
        expenseInA.setRecordedBy(ownerA);
        expenseInA.setStatus(ExpenseStatus.ACTIVE);
        expenseInA = expenseRepository.save(expenseInA);
    }

    @Test
    void householdMemberCanRenderAllExpenseViewsWithoutTemplateError() throws Exception {
        mockMvc.perform(get("/expenses").with(user(new CustomUserDetails(memberA))))
                .andExpect(status().isOk())
                .andExpect(view().name("expense/list"));

        mockMvc.perform(get("/expenses/statistics").with(user(new CustomUserDetails(memberA))))
                .andExpect(status().isOk())
                .andExpect(view().name("expense/statistics"));

        mockMvc.perform(get("/expenses/new").with(user(new CustomUserDetails(memberA))))
                .andExpect(status().isOk())
                .andExpect(view().name("expense/form"));

        mockMvc.perform(get("/expenses/" + expenseInA.getId()).with(user(new CustomUserDetails(memberA))))
                .andExpect(status().isOk())
                .andExpect(view().name("expense/detail"));
    }

    @Test
    void invalidAmountAndFutureDateAreRejectedByValidation() throws Exception {
        // Amount <= 0
        mockMvc.perform(post("/expenses")
                        .with(user(new CustomUserDetails(ownerA)))
                        .with(csrf())
                        .param("amount", "0")
                        .param("category", "FOOD")
                        .param("description", "Số tiền 0")
                        .param("expenseDate", LocalDate.now().toString()))
                .andExpect(status().isOk())
                .andExpect(view().name("expense/form"))
                .andExpect(model().attributeHasFieldErrors("expenseForm", "amount"));

        // Negative amount
        mockMvc.perform(post("/expenses")
                        .with(user(new CustomUserDetails(ownerA)))
                        .with(csrf())
                        .param("amount", "-50000")
                        .param("category", "FOOD")
                        .param("description", "Số tiền âm")
                        .param("expenseDate", LocalDate.now().toString()))
                .andExpect(status().isOk())
                .andExpect(view().name("expense/form"))
                .andExpect(model().attributeHasFieldErrors("expenseForm", "amount"));

        // Future expenseDate
        mockMvc.perform(post("/expenses")
                        .with(user(new CustomUserDetails(ownerA)))
                        .with(csrf())
                        .param("amount", "100000")
                        .param("category", "FOOD")
                        .param("description", "Ngày tương lai")
                        .param("expenseDate", LocalDate.now().plusDays(2).toString()))
                .andExpect(status().isOk())
                .andExpect(view().name("expense/form"))
                .andExpect(model().attributeHasFieldErrors("expenseForm", "expenseDate"));
    }

    @Test
    void crossHouseholdExpenseAccessAndCrossHouseholdPetLinkAreForbidden() throws Exception {
        // Owner B cannot view or archive Household A's expense
        mockMvc.perform(get("/expenses/" + expenseInA.getId())
                        .with(user(new CustomUserDetails(ownerB))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/expenses/" + expenseInA.getId() + "/archive")
                        .with(user(new CustomUserDetails(ownerB)))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        // Admin outside Household A cannot access Household A's expense
        mockMvc.perform(get("/expenses/" + expenseInA.getId())
                        .with(user(new CustomUserDetails(adminOutsider))))
                .andExpect(status().isForbidden());

        // Owner A cannot create an expense linked to Pet B (belongs to Household B)
        mockMvc.perform(post("/expenses")
                        .with(user(new CustomUserDetails(ownerA)))
                        .with(csrf())
                        .param("amount", "150000")
                        .param("category", "GROOMING")
                        .param("description", "Gán nhầm thú cưng nhà khác")
                        .param("expenseDate", LocalDate.now().toString())
                        .param("petId", petB.getId().toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    void updatingAndArchivingExpenseRecalculatesMonthlyTotalsAccurately() throws Exception {
        LocalDate today = LocalDate.now();
        MonthlyExpenseStatsDto initial = expenseService.getMonthlyStatistics(
                ownerA.getId(), hhA.getId(), today.getYear(), today.getMonthValue()
        );
        assertThat(initial.monthlyTotal()).isEqualByComparingTo("200000.00");

        // Update amount from 200,000 -> 350,000
        mockMvc.perform(post("/expenses/" + expenseInA.getId() + "/edit")
                        .with(user(new CustomUserDetails(ownerA)))
                        .with(csrf())
                        .param("amount", "350000")
                        .param("category", "FOOD")
                        .param("description", "Mua hạt cá hồi (cập nhật giá)")
                        .param("expenseDate", today.toString())
                        .param("petId", petA.getId().toString()))
                .andExpect(status().is3xxRedirection());

        MonthlyExpenseStatsDto afterUpdate = expenseService.getMonthlyStatistics(
                ownerA.getId(), hhA.getId(), today.getYear(), today.getMonthValue()
        );
        assertThat(afterUpdate.monthlyTotal()).isEqualByComparingTo("350000.00");
        assertThat(afterUpdate.monthlyCount()).isEqualTo(1L);

        // Archive -> monthly total drops to 0
        mockMvc.perform(post("/expenses/" + expenseInA.getId() + "/archive")
                        .with(user(new CustomUserDetails(ownerA)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection());

        MonthlyExpenseStatsDto afterArchive = expenseService.getMonthlyStatistics(
                ownerA.getId(), hhA.getId(), today.getYear(), today.getMonthValue()
        );
        assertThat(afterArchive.monthlyTotal()).isEqualByComparingTo("0");
        assertThat(afterArchive.monthlyCount()).isZero();

        // Restore -> monthly total returns to 350,000
        mockMvc.perform(post("/expenses/" + expenseInA.getId() + "/restore")
                        .with(user(new CustomUserDetails(ownerA)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection());

        MonthlyExpenseStatsDto afterRestore = expenseService.getMonthlyStatistics(
                ownerA.getId(), hhA.getId(), today.getYear(), today.getMonthValue()
        );
        assertThat(afterRestore.monthlyTotal()).isEqualByComparingTo("350000.00");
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
}
