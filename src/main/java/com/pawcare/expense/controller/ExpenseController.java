package com.pawcare.expense.controller;

import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.expense.dto.CurrencyFormatter;
import com.pawcare.expense.dto.ExpenseDto;
import com.pawcare.expense.dto.ExpenseForm;
import com.pawcare.expense.dto.MonthlyExpenseStatsDto;
import com.pawcare.expense.entity.ExpenseCategory;
import com.pawcare.expense.entity.ExpenseStatus;
import com.pawcare.expense.service.ExpenseService;
import com.pawcare.household.dto.HouseholdDetailDto;
import com.pawcare.household.service.HouseholdService;
import com.pawcare.pet.dto.PetSummaryDto;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.service.PetService;
import com.pawcare.security.ActiveHouseholdResolver;
import com.pawcare.security.CustomUserDetails;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Controller
@RequestMapping("/expenses")
public class ExpenseController {

    private final ExpenseService expenseService;
    private final HouseholdService householdService;
    private final PetService petService;
    private final ActiveHouseholdResolver activeHouseholdResolver;

    public ExpenseController(
            ExpenseService expenseService,
            HouseholdService householdService,
            PetService petService,
            ActiveHouseholdResolver activeHouseholdResolver
    ) {
        this.expenseService = expenseService;
        this.householdService = householdService;
        this.petService = petService;
        this.activeHouseholdResolver = activeHouseholdResolver;
    }

    @GetMapping
    public String listExpenses(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "status", defaultValue = "ACTIVE") ExpenseStatus status,
            @RequestParam(name = "petId", required = false) Long petId,
            @RequestParam(name = "category", required = false) ExpenseCategory category,
            @RequestParam(name = "from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(name = "to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(name = "q", required = false) String keyword,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<Long> hhOpt = activeHouseholdResolver.resolveActiveHouseholdId(currentUser.getUserId(), session);
        if (hhOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute("warningMessage",
                    "Hãy tạo hoặc tham gia một hộ gia đình trước khi quản lý chi phí.");
            return "redirect:/households";
        }

        Long householdId = hhOpt.get();
        HouseholdDetailDto household = householdService.getHouseholdDetail(currentUser.getUserId(), householdId);
        List<PetSummaryDto> pets = petService.listPets(currentUser.getUserId(), householdId, PetStatus.ACTIVE, null, null);
        List<ExpenseDto> expenses = expenseService.searchExpenses(
                currentUser.getUserId(), householdId, status, petId, category, fromDate, toDate, keyword
        );

        LocalDate now = LocalDate.now();
        MonthlyExpenseStatsDto currentMonthStats = expenseService.getMonthlyStatistics(
                currentUser.getUserId(), householdId, now.getYear(), now.getMonthValue()
        );

        BigDecimal filteredTotal = expenses.stream()
                .map(ExpenseDto::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        model.addAttribute("pageTitle", "Quản lý chi phí – PawCare");
        model.addAttribute("household", household);
        model.addAttribute("pets", pets);
        model.addAttribute("expenses", expenses);
        model.addAttribute("currentMonthStats", currentMonthStats);
        model.addAttribute("filteredTotalFormatted", CurrencyFormatter.formatVnd(filteredTotal));
        model.addAttribute("selectedStatus", status);
        model.addAttribute("selectedPetId", petId);
        model.addAttribute("selectedCategory", category);
        model.addAttribute("fromDate", fromDate);
        model.addAttribute("toDate", toDate);
        model.addAttribute("keyword", keyword == null ? "" : keyword);
        model.addAttribute("categoryOptions", ExpenseCategory.values());
        model.addAttribute("activeExpenseTab", "list");
        return "expense/list";
    }

    @GetMapping("/statistics")
    public String viewStatistics(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "year", required = false) Integer year,
            @RequestParam(name = "month", required = false) Integer month,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<Long> hhOpt = activeHouseholdResolver.resolveActiveHouseholdId(currentUser.getUserId(), session);
        if (hhOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute("warningMessage",
                    "Hãy tạo hoặc tham gia một hộ gia đình trước khi xem thống kê chi phí.");
            return "redirect:/households";
        }

        LocalDate today = LocalDate.now();
        int effectiveYear = (year == null || year < 2000 || year > 2100) ? today.getYear() : year;
        int effectiveMonth = (month == null || month < 1 || month > 12) ? today.getMonthValue() : month;

        Long householdId = hhOpt.get();
        HouseholdDetailDto household = householdService.getHouseholdDetail(currentUser.getUserId(), householdId);
        MonthlyExpenseStatsDto stats = expenseService.getMonthlyStatistics(
                currentUser.getUserId(), householdId, effectiveYear, effectiveMonth
        );

        model.addAttribute("pageTitle", "Thống kê chi phí tháng " + effectiveMonth + "/" + effectiveYear + " – PawCare");
        model.addAttribute("household", household);
        model.addAttribute("stats", stats);
        model.addAttribute("selectedYear", effectiveYear);
        model.addAttribute("selectedMonth", effectiveMonth);
        model.addAttribute("yearOptions", List.of(today.getYear() - 2, today.getYear() - 1, today.getYear(), today.getYear() + 1));
        model.addAttribute("activeExpenseTab", "statistics");
        return "expense/statistics";
    }

    @GetMapping("/new")
    public String showCreateForm(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<Long> hhOpt = activeHouseholdResolver.resolveActiveHouseholdId(currentUser.getUserId(), session);
        if (hhOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute("warningMessage",
                    "Hãy tạo hoặc tham gia một hộ gia đình trước khi ghi nhận chi phí.");
            return "redirect:/households";
        }

        Long householdId = hhOpt.get();
        HouseholdDetailDto household = householdService.getHouseholdDetail(currentUser.getUserId(), householdId);
        if (household.isLocked()) {
            redirectAttributes.addFlashAttribute("warningMessage",
                    "Hộ gia đình đang tạm khóa nên không thể thêm khoản chi mới.");
            return "redirect:/expenses";
        }

        List<PetSummaryDto> pets = petService.listPets(currentUser.getUserId(), householdId, PetStatus.ACTIVE, null, null);
        ExpenseForm form = new ExpenseForm();
        form.setExpenseDate(LocalDate.now());

        populateFormModel(model, household, pets, form, false, null);
        return "expense/form";
    }

    @PostMapping
    public String createExpense(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @Valid @ModelAttribute("expenseForm") ExpenseForm expenseForm,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<Long> hhOpt = activeHouseholdResolver.resolveActiveHouseholdId(currentUser.getUserId(), session);
        if (hhOpt.isEmpty()) {
            throw new AccessDeniedHouseholdException("Bạn chưa thuộc hộ gia đình nào đang hoạt động.");
        }

        Long householdId = hhOpt.get();
        HouseholdDetailDto household = householdService.getHouseholdDetail(currentUser.getUserId(), householdId);
        List<PetSummaryDto> pets = petService.listPets(currentUser.getUserId(), householdId, PetStatus.ACTIVE, null, null);

        if (bindingResult.hasErrors()) {
            populateFormModel(model, household, pets, expenseForm, false, null);
            return "expense/form";
        }

        try {
            ExpenseDto created = expenseService.createExpense(currentUser.getUserId(), householdId, expenseForm);
            redirectAttributes.addFlashAttribute("successMessage", "Đã thêm khoản chi phí thành công.");
            return "redirect:/expenses/" + created.id();
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/expenses";
        }
    }

    @GetMapping("/{id}")
    public String viewExpenseDetail(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            Model model
    ) {
        ExpenseDto expense = expenseService.getExpenseDetail(currentUser.getUserId(), id);
        HouseholdDetailDto household = householdService.getHouseholdDetail(currentUser.getUserId(), expense.householdId());

        model.addAttribute("pageTitle", expense.description() + " – Chi phí – PawCare");
        model.addAttribute("household", household);
        model.addAttribute("expense", expense);
        model.addAttribute("activeExpenseTab", "list");
        return "expense/detail";
    }

    @GetMapping("/{id}/edit")
    public String showEditForm(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        ExpenseDto expense = expenseService.getExpenseDetail(currentUser.getUserId(), id);
        if (!expense.canManage()) {
            throw new AccessDeniedHouseholdException("Bạn không có quyền chỉnh sửa khoản chi phí này.");
        }
        if (expense.isArchived()) {
            redirectAttributes.addFlashAttribute("warningMessage",
                    "Không thể chỉnh sửa khoản chi đang lưu trữ. Hãy khôi phục trước.");
            return "redirect:/expenses/" + id;
        }

        HouseholdDetailDto household = householdService.getHouseholdDetail(currentUser.getUserId(), expense.householdId());
        List<PetSummaryDto> pets = petService.listPets(currentUser.getUserId(), expense.householdId(), PetStatus.ACTIVE, null, null);

        populateFormModel(model, household, pets, expense.toForm(), true, id);
        return "expense/form";
    }

    @PostMapping("/{id}/edit")
    public String updateExpense(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @Valid @ModelAttribute("expenseForm") ExpenseForm expenseForm,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        ExpenseDto existing = expenseService.getExpenseDetail(currentUser.getUserId(), id);
        if (!existing.canManage()) {
            throw new AccessDeniedHouseholdException("Bạn không có quyền chỉnh sửa khoản chi phí này.");
        }

        if (bindingResult.hasErrors()) {
            HouseholdDetailDto household = householdService.getHouseholdDetail(currentUser.getUserId(), existing.householdId());
            List<PetSummaryDto> pets = petService.listPets(currentUser.getUserId(), existing.householdId(), PetStatus.ACTIVE, null, null);
            populateFormModel(model, household, pets, expenseForm, true, id);
            return "expense/form";
        }

        try {
            expenseService.updateExpense(currentUser.getUserId(), id, expenseForm);
            redirectAttributes.addFlashAttribute("successMessage", "Cập nhật khoản chi phí thành công.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/expenses/" + id;
    }

    @PostMapping("/{id}/archive")
    public String archiveExpense(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            expenseService.archiveExpense(currentUser.getUserId(), id);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã lưu trữ khoản chi phí. Khoản này đã được trừ khỏi tổng thống kê.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/expenses/" + id;
    }

    @PostMapping("/{id}/restore")
    public String restoreExpense(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            expenseService.restoreExpense(currentUser.getUserId(), id);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã khôi phục khoản chi phí vào danh sách tính tổng.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/expenses/" + id;
    }

    private void populateFormModel(
            Model model,
            HouseholdDetailDto household,
            List<PetSummaryDto> pets,
            ExpenseForm form,
            boolean isEdit,
            Long expenseId
    ) {
        model.addAttribute("pageTitle", isEdit ? "Chỉnh sửa khoản chi – PawCare" : "Ghi nhận chi phí mới – PawCare");
        model.addAttribute("household", household);
        model.addAttribute("pets", pets);
        model.addAttribute("expenseForm", form);
        model.addAttribute("isEdit", isEdit);
        model.addAttribute("expenseId", expenseId);
        model.addAttribute("categoryOptions", ExpenseCategory.values());
        model.addAttribute("activeExpenseTab", "list");
    }
}
