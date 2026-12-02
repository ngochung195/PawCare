package com.pawcare.expense.repository;

import com.pawcare.expense.entity.Expense;
import com.pawcare.expense.entity.ExpenseCategory;
import com.pawcare.expense.entity.ExpenseStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {

    @Query("""
            SELECT e FROM Expense e
            JOIN FETCH e.household h
            JOIN FETCH e.recordedBy rb
            LEFT JOIN FETCH e.pet p
            WHERE e.id = :id
            """)
    Optional<Expense> findByIdWithDetails(@Param("id") Long id);

    @Query("""
            SELECT e FROM Expense e
            JOIN FETCH e.recordedBy rb
            LEFT JOIN FETCH e.pet p
            WHERE e.household.id = :householdId
              AND e.status = :status
              AND (:petId IS NULL OR p.id = :petId)
              AND (:category IS NULL OR e.category = :category)
              AND (:fromDate IS NULL OR e.expenseDate >= :fromDate)
              AND (:toDate IS NULL OR e.expenseDate <= :toDate)
              AND (:keyword IS NULL
                   OR LOWER(e.description) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(e.notes, '')) LIKE LOWER(CONCAT('%', :keyword, '%')))
            ORDER BY e.expenseDate DESC, e.id DESC
            """)
    List<Expense> searchExpenses(
            @Param("householdId") Long householdId,
            @Param("status") ExpenseStatus status,
            @Param("petId") Long petId,
            @Param("category") ExpenseCategory category,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("keyword") String keyword
    );

    @Query("""
            SELECT COALESCE(SUM(e.amount), 0)
            FROM Expense e
            WHERE e.household.id = :householdId
              AND e.status = com.pawcare.expense.entity.ExpenseStatus.ACTIVE
              AND e.expenseDate >= :fromDate
              AND e.expenseDate <= :toDate
            """)
    BigDecimal sumActiveAmountInPeriod(
            @Param("householdId") Long householdId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate
    );

    @Query("""
            SELECT COALESCE(SUM(e.amount), 0)
            FROM Expense e
            WHERE e.status = com.pawcare.expense.entity.ExpenseStatus.ACTIVE
            """)
    BigDecimal sumAllActiveAmount();

    @Query("""
            SELECT COUNT(e)
            FROM Expense e
            WHERE e.household.id = :householdId
              AND e.status = com.pawcare.expense.entity.ExpenseStatus.ACTIVE
              AND e.expenseDate >= :fromDate
              AND e.expenseDate <= :toDate
            """)
    long countActiveInPeriod(
            @Param("householdId") Long householdId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate
    );

    @Query("""
            SELECT e.category AS category,
                   COALESCE(SUM(e.amount), 0) AS totalAmount,
                   COUNT(e) AS expenseCount
            FROM Expense e
            WHERE e.household.id = :householdId
              AND e.status = com.pawcare.expense.entity.ExpenseStatus.ACTIVE
              AND e.expenseDate >= :fromDate
              AND e.expenseDate <= :toDate
            GROUP BY e.category
            ORDER BY SUM(e.amount) DESC
            """)
    List<CategoryTotalProjection> summarizeActiveByCategory(
            @Param("householdId") Long householdId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate
    );

    @Query("""
            SELECT MONTH(e.expenseDate) AS monthNumber,
                   COALESCE(SUM(e.amount), 0) AS totalAmount,
                   COUNT(e) AS expenseCount
            FROM Expense e
            WHERE e.household.id = :householdId
              AND e.status = com.pawcare.expense.entity.ExpenseStatus.ACTIVE
              AND e.expenseDate >= :yearStart
              AND e.expenseDate <= :yearEnd
            GROUP BY MONTH(e.expenseDate)
            ORDER BY MONTH(e.expenseDate) ASC
            """)
    List<MonthlyTotalProjection> summarizeActiveByMonthInYear(
            @Param("householdId") Long householdId,
            @Param("yearStart") LocalDate yearStart,
            @Param("yearEnd") LocalDate yearEnd
    );

    @Query("""
            SELECT COALESCE(SUM(e.amount), 0)
            FROM Expense e
            WHERE e.household.id = :householdId
              AND e.status = com.pawcare.expense.entity.ExpenseStatus.ACTIVE
            """)
    BigDecimal sumAllActiveAmountByHousehold(@Param("householdId") Long householdId);

    long countByHouseholdIdAndStatus(Long householdId, ExpenseStatus status);

    interface CategoryTotalProjection {
        ExpenseCategory getCategory();
        BigDecimal getTotalAmount();
        long getExpenseCount();
    }

    interface MonthlyTotalProjection {
        int getMonthNumber();
        BigDecimal getTotalAmount();
        long getExpenseCount();
    }
}
