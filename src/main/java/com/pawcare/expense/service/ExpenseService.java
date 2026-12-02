package com.pawcare.expense.service;

import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.expense.dto.CategorySummaryDto;
import com.pawcare.expense.dto.ExpenseDto;
import com.pawcare.expense.dto.ExpenseForm;
import com.pawcare.expense.dto.MonthlyExpenseStatsDto;
import com.pawcare.expense.entity.Expense;
import com.pawcare.expense.entity.ExpenseCategory;
import com.pawcare.expense.entity.ExpenseStatus;
import com.pawcare.expense.repository.ExpenseRepository;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.security.HouseholdAccessGuard;
import com.pawcare.user.entity.User;
import com.pawcare.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class ExpenseService {

    private final ExpenseRepository expenseRepository;
    private final PetRepository petRepository;
    private final UserRepository userRepository;
    private final HouseholdAccessGuard accessGuard;

    public ExpenseService(
            ExpenseRepository expenseRepository,
            PetRepository petRepository,
            UserRepository userRepository,
            HouseholdAccessGuard accessGuard
    ) {
        this.expenseRepository = expenseRepository;
        this.petRepository = petRepository;
        this.userRepository = userRepository;
        this.accessGuard = accessGuard;
    }

    public List<ExpenseDto> searchExpenses(
            Long userId,
            Long householdId,
            ExpenseStatus status,
            Long petId,
            ExpenseCategory category,
            LocalDate fromDate,
            LocalDate toDate,
            String keyword
    ) {
        HouseholdMember membership = accessGuard.requireMemberAllowLocked(userId, householdId);
        ExpenseStatus effectiveStatus = status == null ? ExpenseStatus.ACTIVE : status;
        String effectiveKeyword = (keyword == null || keyword.isBlank()) ? null : keyword.trim();

        return expenseRepository.searchExpenses(
                        householdId, effectiveStatus, petId, category, fromDate, toDate, effectiveKeyword
                )
                .stream()
                .map(e -> ExpenseDto.from(e, canManageExpense(membership, e)))
                .toList();
    }

    public ExpenseDto getExpenseDetail(Long userId, Long expenseId) {
        Expense expense = findExpenseOrThrow(expenseId);
        HouseholdMember membership = accessGuard.requireMemberAllowLocked(userId, expense.getHousehold().getId());
        return ExpenseDto.from(expense, canManageExpense(membership, expense));
    }

    public MonthlyExpenseStatsDto getMonthlyStatistics(Long userId, Long householdId, int year, int month) {
        accessGuard.requireMemberAllowLocked(userId, householdId);

        YearMonth ym = YearMonth.of(year, month);
        LocalDate monthStart = ym.atDay(1);
        LocalDate monthEnd = ym.atEndOfMonth();

        BigDecimal monthlyTotal = expenseRepository.sumActiveAmountInPeriod(householdId, monthStart, monthEnd);
        long monthlyCount = expenseRepository.countActiveInPeriod(householdId, monthStart, monthEnd);
        BigDecimal average = monthlyCount > 0
                ? monthlyTotal.divide(BigDecimal.valueOf(monthlyCount), 0, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        List<ExpenseRepository.CategoryTotalProjection> rawCategories =
                expenseRepository.summarizeActiveByCategory(householdId, monthStart, monthEnd);

        List<CategorySummaryDto> categories = new ArrayList<>();
        for (ExpenseRepository.CategoryTotalProjection proj : rawCategories) {
            int pct = monthlyTotal.compareTo(BigDecimal.ZERO) > 0
                    ? proj.getTotalAmount()
                    .multiply(BigDecimal.valueOf(100))
                    .divide(monthlyTotal, 0, RoundingMode.HALF_UP)
                    .intValue()
                    : 0;
            categories.add(new CategorySummaryDto(
                    proj.getCategory(),
                    proj.getTotalAmount(),
                    proj.getExpenseCount(),
                    pct
            ));
        }

        // Yearly trend (12 months)
        LocalDate yearStart = LocalDate.of(year, 1, 1);
        LocalDate yearEnd = LocalDate.of(year, 12, 31);
        List<ExpenseRepository.MonthlyTotalProjection> rawMonths =
                expenseRepository.summarizeActiveByMonthInYear(householdId, yearStart, yearEnd);

        Map<Integer, ExpenseRepository.MonthlyTotalProjection> byMonth = new HashMap<>();
        BigDecimal yearlyTotal = BigDecimal.ZERO;
        BigDecimal maxMonthTotal = BigDecimal.ZERO;
        for (ExpenseRepository.MonthlyTotalProjection mp : rawMonths) {
            byMonth.put(mp.getMonthNumber(), mp);
            yearlyTotal = yearlyTotal.add(mp.getTotalAmount());
            if (mp.getTotalAmount().compareTo(maxMonthTotal) > 0) {
                maxMonthTotal = mp.getTotalAmount();
            }
        }

        List<MonthlyExpenseStatsDto.MonthTrendItem> trend = new ArrayList<>(12);
        for (int m = 1; m <= 12; m++) {
            ExpenseRepository.MonthlyTotalProjection mp = byMonth.get(m);
            BigDecimal mTotal = mp != null ? mp.getTotalAmount() : BigDecimal.ZERO;
            long mCount = mp != null ? mp.getExpenseCount() : 0L;
            int barPct = maxMonthTotal.compareTo(BigDecimal.ZERO) > 0
                    ? mTotal.multiply(BigDecimal.valueOf(100))
                    .divide(maxMonthTotal, 0, RoundingMode.HALF_UP)
                    .intValue()
                    : 0;
            trend.add(new MonthlyExpenseStatsDto.MonthTrendItem(m, mTotal, mCount, barPct, m == month));
        }

        return new MonthlyExpenseStatsDto(
                year, month, monthlyTotal, monthlyCount, average, yearlyTotal, categories, trend
        );
    }

    @Transactional
    public ExpenseDto createExpense(Long userId, Long householdId, ExpenseForm form) {
        HouseholdMember membership = accessGuard.requireActiveMember(userId, householdId);
        validateAmountPositive(form.getAmount());

        Pet pet = resolvePetInHousehold(householdId, form.getPetId());
        User recorder = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người dùng."));

        Expense expense = new Expense();
        expense.setHousehold(membership.getHousehold());
        expense.setPet(pet);
        applyEditableFields(form, expense);
        expense.setRecordedBy(recorder);
        expense.setStatus(ExpenseStatus.ACTIVE);

        Expense saved = expenseRepository.save(expense);
        return ExpenseDto.from(saved, true);
    }

    @Transactional
    public ExpenseDto updateExpense(Long userId, Long expenseId, ExpenseForm form) {
        Expense expense = findExpenseOrThrow(expenseId);
        HouseholdMember membership = accessGuard.requireActiveMember(userId, expense.getHousehold().getId());
        requireManagePermission(membership, expense);
        validateAmountPositive(form.getAmount());

        if (expense.getStatus() == ExpenseStatus.ARCHIVED) {
            throw new BusinessRuleException("Không thể chỉnh sửa khoản chi đang lưu trữ. Hãy khôi phục trước.");
        }

        Pet pet = resolvePetInHousehold(expense.getHousehold().getId(), form.getPetId());
        expense.setPet(pet);
        applyEditableFields(form, expense);

        Expense saved = expenseRepository.save(expense);
        return ExpenseDto.from(saved, true);
    }

    @Transactional
    public void archiveExpense(Long userId, Long expenseId) {
        Expense expense = findExpenseOrThrow(expenseId);
        HouseholdMember membership = accessGuard.requireActiveMember(userId, expense.getHousehold().getId());
        requireManagePermission(membership, expense);

        if (expense.getStatus() == ExpenseStatus.ARCHIVED) {
            throw new BusinessRuleException("Khoản chi này đã được lưu trữ trước đó.");
        }

        expense.setStatus(ExpenseStatus.ARCHIVED);
        expense.setArchivedAt(Instant.now());
        expenseRepository.save(expense);
    }

    @Transactional
    public void restoreExpense(Long userId, Long expenseId) {
        Expense expense = findExpenseOrThrow(expenseId);
        HouseholdMember membership = accessGuard.requireActiveMember(userId, expense.getHousehold().getId());
        requireManagePermission(membership, expense);

        if (expense.getStatus() == ExpenseStatus.ACTIVE) {
            throw new BusinessRuleException("Khoản chi này hiện đang hiển thị.");
        }

        expense.setStatus(ExpenseStatus.ACTIVE);
        expense.setArchivedAt(null);
        expenseRepository.save(expense);
    }

    private Expense findExpenseOrThrow(Long expenseId) {
        return expenseRepository.findByIdWithDetails(expenseId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy khoản chi phí."));
    }

    private Pet resolvePetInHousehold(Long householdId, Long petId) {
        if (petId == null) {
            return null;
        }
        Pet pet = petRepository.findByIdWithHousehold(petId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hồ sơ thú cưng."));
        if (!pet.getHousehold().getId().equals(householdId)) {
            throw new AccessDeniedHouseholdException("Thú cưng không thuộc hộ gia đình hiện tại.");
        }
        return pet;
    }

    private void validateAmountPositive(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessRuleException("Số tiền chi tiêu phải lớn hơn 0.");
        }
    }

    private boolean canManageExpense(HouseholdMember membership, Expense expense) {
        return membership.getRole() == HouseholdRole.OWNER
                || expense.getRecordedBy().getId().equals(membership.getUser().getId());
    }

    private void requireManagePermission(HouseholdMember membership, Expense expense) {
        if (!canManageExpense(membership, expense)) {
            throw new AccessDeniedHouseholdException("Bạn không có quyền chỉnh sửa hoặc lưu trữ khoản chi của thành viên khác.");
        }
    }

    private void applyEditableFields(ExpenseForm form, Expense expense) {
        expense.setCategory(form.getCategory());
        expense.setAmount(form.getAmount().setScale(2, RoundingMode.HALF_UP));
        expense.setExpenseDate(form.getExpenseDate());
        expense.setDescription(form.getDescription().trim());
        expense.setNotes(form.getNotes() != null && !form.getNotes().isBlank() ? form.getNotes().trim() : null);
    }
}
