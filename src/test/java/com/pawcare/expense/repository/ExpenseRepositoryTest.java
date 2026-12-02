package com.pawcare.expense.repository;

import com.pawcare.expense.entity.Expense;
import com.pawcare.expense.entity.ExpenseCategory;
import com.pawcare.expense.entity.ExpenseStatus;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
class ExpenseRepositoryTest {

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private HouseholdRepository householdRepository;
    @Autowired
    private ExpenseRepository expenseRepository;

    private User owner;
    private Household hhA;
    private Household hhB;

    @BeforeEach
    void setUp() {
        owner = new User();
        owner.setEmail("expense-repo@test.local");
        owner.setPasswordHash("encoded");
        owner.setFullName("Chủ Hộ Chi Phí");
        owner.setRole(SystemRole.USER);
        owner.setStatus(UserStatus.ACTIVE);
        owner = userRepository.save(owner);

        hhA = new Household();
        hhA.setName("Nhà A");
        hhA.setStatus(HouseholdStatus.ACTIVE);
        hhA.setCreatedBy(owner);
        hhA = householdRepository.save(hhA);

        hhB = new Household();
        hhB.setName("Nhà B");
        hhB.setStatus(HouseholdStatus.ACTIVE);
        hhB.setCreatedBy(owner);
        hhB = householdRepository.save(hhB);
    }

    @Test
    void monthlySumAndCategorySummaryExcludeArchivedAndOtherHouseholds() {
        saveExpense(hhA, ExpenseCategory.FOOD, new BigDecimal("300000.00"), LocalDate.of(2026, 5, 5), ExpenseStatus.ACTIVE);
        saveExpense(hhA, ExpenseCategory.FOOD, new BigDecimal("150000.00"), LocalDate.of(2026, 5, 18), ExpenseStatus.ACTIVE);
        saveExpense(hhA, ExpenseCategory.VACCINATION, new BigDecimal("250000.00"), LocalDate.of(2026, 5, 20), ExpenseStatus.ACTIVE);
        // Archived in May -> MUST be excluded
        saveExpense(hhA, ExpenseCategory.GROOMING, new BigDecimal("400000.00"), LocalDate.of(2026, 5, 22), ExpenseStatus.ARCHIVED);
        // Different month (June) -> MUST be excluded from May
        saveExpense(hhA, ExpenseCategory.FOOD, new BigDecimal("100000.00"), LocalDate.of(2026, 6, 1), ExpenseStatus.ACTIVE);
        // Different household -> MUST be excluded
        saveExpense(hhB, ExpenseCategory.FOOD, new BigDecimal("999000.00"), LocalDate.of(2026, 5, 10), ExpenseStatus.ACTIVE);

        LocalDate mayStart = LocalDate.of(2026, 5, 1);
        LocalDate mayEnd = LocalDate.of(2026, 5, 31);

        BigDecimal maySum = expenseRepository.sumActiveAmountInPeriod(hhA.getId(), mayStart, mayEnd);
        long mayCount = expenseRepository.countActiveInPeriod(hhA.getId(), mayStart, mayEnd);
        List<ExpenseRepository.CategoryTotalProjection> categories =
                expenseRepository.summarizeActiveByCategory(hhA.getId(), mayStart, mayEnd);

        assertThat(maySum).isEqualByComparingTo("700000.00");
        assertThat(mayCount).isEqualTo(3L);
        assertThat(categories).hasSize(2);
        assertThat(categories.get(0).getCategory()).isEqualTo(ExpenseCategory.FOOD);
        assertThat(categories.get(0).getTotalAmount()).isEqualByComparingTo("450000.00");
        assertThat(categories.get(1).getCategory()).isEqualTo(ExpenseCategory.VACCINATION);
        assertThat(categories.get(1).getTotalAmount()).isEqualByComparingTo("250000.00");
    }

    private void saveExpense(
            Household hh,
            ExpenseCategory category,
            BigDecimal amount,
            LocalDate date,
            ExpenseStatus status
    ) {
        Expense e = new Expense();
        e.setHousehold(hh);
        e.setCategory(category);
        e.setAmount(amount);
        e.setExpenseDate(date);
        e.setDescription("Chi phí test " + category.name());
        e.setRecordedBy(owner);
        e.setStatus(status);
        expenseRepository.save(e);
    }
}
