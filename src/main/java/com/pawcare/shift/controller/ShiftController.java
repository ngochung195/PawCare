package com.pawcare.shift.controller;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.employee.dto.EmployeeSummaryDto;
import com.pawcare.employee.entity.EmploymentStatus;
import com.pawcare.employee.service.EmployeeService;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.security.ActiveOrganizationResolver;
import com.pawcare.security.CustomUserDetails;
import com.pawcare.security.OrganizationAccessGuard;
import com.pawcare.security.OrganizationContext;
import com.pawcare.shift.dto.ShiftAssignmentDto;
import com.pawcare.shift.dto.ShiftAssignmentForm;
import com.pawcare.shift.dto.WorkShiftDto;
import com.pawcare.shift.dto.WorkShiftForm;
import com.pawcare.shift.service.ShiftService;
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

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Controller
@RequestMapping("/shop/shifts")
public class ShiftController {

    private final ShiftService shiftService;
    private final EmployeeService employeeService;
    private final ActiveOrganizationResolver activeOrganizationResolver;
    private final OrganizationAccessGuard organizationAccessGuard;

    public ShiftController(
            ShiftService shiftService,
            EmployeeService employeeService,
            ActiveOrganizationResolver activeOrganizationResolver,
            OrganizationAccessGuard organizationAccessGuard
    ) {
        this.shiftService = shiftService;
        this.employeeService = employeeService;
        this.activeOrganizationResolver = activeOrganizationResolver;
        this.organizationAccessGuard = organizationAccessGuard;
    }

    @GetMapping
    public String viewSchedule(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "view", defaultValue = "week") String viewMode,
            @RequestParam(name = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(name = "employeeId", required = false) Long employeeId,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_VIEW
        );

        boolean isDayView = "day".equalsIgnoreCase(viewMode);
        LocalDate selectedDate = date != null ? date : LocalDate.now();
        LocalDate weekStart = selectedDate.with(DayOfWeek.MONDAY);
        LocalDate weekEnd = weekStart.plusDays(6);

        List<ShiftAssignmentDto> assignments = isDayView
                ? shiftService.getDailySchedule(currentUser.getUserId(), shop.organizationId(), selectedDate, employeeId)
                : shiftService.getWeeklySchedule(currentUser.getUserId(), shop.organizationId(), selectedDate, employeeId);

        List<LocalDate> displayDays = new ArrayList<>();
        if (isDayView) {
            displayDays.add(selectedDate);
        } else {
            for (int i = 0; i < 7; i++) {
                displayDays.add(weekStart.plusDays(i));
            }
        }

        Map<LocalDate, List<ShiftAssignmentDto>> assignmentsByDate = new LinkedHashMap<>();
        Map<LocalDate, Long> workingEmployeeCountByDate = new LinkedHashMap<>();
        for (LocalDate d : displayDays) {
            assignmentsByDate.put(d, new ArrayList<>());
            workingEmployeeCountByDate.put(d, 0L);
        }
        for (ShiftAssignmentDto a : assignments) {
            assignmentsByDate.computeIfAbsent(a.workDate(), k -> new ArrayList<>()).add(a);
        }
        for (Map.Entry<LocalDate, List<ShiftAssignmentDto>> entry : assignmentsByDate.entrySet()) {
            long distinctWorkingEmployees = entry.getValue().stream()
                    .filter(a -> a.status().occupiesEmployeeSchedule())
                    .map(ShiftAssignmentDto::employeeId)
                    .distinct()
                    .count();
            workingEmployeeCountByDate.put(entry.getKey(), distinctWorkingEmployees);
        }

        boolean canManageShift = organizationAccessGuard.hasPermission(
                currentUser.getUserId(), shop.organizationId(), PermissionMatrix.SHIFT_MANAGE
        );

        List<EmployeeSummaryDto> allEmployees = shiftService.listEmployeesForScheduleFilter(
                currentUser.getUserId(), shop.organizationId()
        );
        List<EmployeeSummaryDto> activeEmployees = allEmployees.stream()
                .filter(e -> e.employmentStatus() == EmploymentStatus.ACTIVE)
                .toList();
        List<WorkShiftDto> activeShiftTemplates = shiftService.listShiftTemplates(
                currentUser.getUserId(), shop.organizationId(), true
        );

        ShiftAssignmentForm assignForm = new ShiftAssignmentForm();
        assignForm.setWorkDate(selectedDate);

        model.addAttribute("pageTitle", "Lịch làm việc – " + shop.organizationName() + " – PawCare");
        model.addAttribute("workspace", shop);
        model.addAttribute("viewMode", isDayView ? "day" : "week");
        model.addAttribute("selectedDate", selectedDate);
        model.addAttribute("weekStart", weekStart);
        model.addAttribute("weekEnd", weekEnd);
        model.addAttribute("prevDate", isDayView ? selectedDate.minusDays(1) : weekStart.minusWeeks(1));
        model.addAttribute("nextDate", isDayView ? selectedDate.plusDays(1) : weekStart.plusWeeks(1));
        model.addAttribute("displayDays", displayDays);
        model.addAttribute("assignmentsByDate", assignmentsByDate);
        model.addAttribute("workingEmployeeCountByDate", workingEmployeeCountByDate);
        model.addAttribute("totalAssignments", assignments.size());
        model.addAttribute("selectedEmployeeId", employeeId);
        model.addAttribute("currentUserId", currentUser.getUserId());
        model.addAttribute("allEmployees", allEmployees);
        model.addAttribute("activeEmployees", activeEmployees);
        model.addAttribute("activeShiftTemplates", activeShiftTemplates);
        model.addAttribute("assignForm", assignForm);
        model.addAttribute("canManageShift", canManageShift);
        model.addAttribute("today", LocalDate.now());
        return "shift/schedule";
    }

    @GetMapping("/templates")
    public String listTemplates(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_VIEW
        );

        boolean canManageShift = organizationAccessGuard.hasPermission(
                currentUser.getUserId(), shop.organizationId(), PermissionMatrix.SHIFT_MANAGE
        );
        List<WorkShiftDto> templates = shiftService.listShiftTemplates(
                currentUser.getUserId(), shop.organizationId(), false
        );

        if (!model.containsAttribute("shiftForm")) {
            model.addAttribute("shiftForm", new WorkShiftForm());
        }
        model.addAttribute("pageTitle", "Mẫu ca làm việc – " + shop.organizationName() + " – PawCare");
        model.addAttribute("workspace", shop);
        model.addAttribute("templates", templates);
        model.addAttribute("canManageShift", canManageShift);
        return "shift/templates";
    }

    @PostMapping("/templates")
    public String createTemplate(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @Valid @ModelAttribute("shiftForm") WorkShiftForm form,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_MANAGE
        );

        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Vui lòng nhập đầy đủ tên và khung giờ của mẫu ca.");
            return "redirect:/shop/shifts/templates";
        }

        try {
            WorkShiftDto created = shiftService.createShiftTemplate(currentUser.getUserId(), shop.organizationId(), form);
            redirectAttributes.addFlashAttribute("successMessage", "Đã tạo mẫu ca \"" + created.name() + "\".");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/shifts/templates";
    }

    @PostMapping("/templates/{shiftId}/edit")
    public String updateTemplate(
            @PathVariable Long shiftId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @Valid @ModelAttribute WorkShiftForm form,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_MANAGE
        );

        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Vui lòng kiểm tra lại thông tin mẫu ca cần sửa.");
            return "redirect:/shop/shifts/templates";
        }

        try {
            shiftService.updateShiftTemplate(currentUser.getUserId(), shop.organizationId(), shiftId, form);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật mẫu ca làm việc.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/shifts/templates";
    }

    @PostMapping("/templates/{shiftId}/toggle")
    public String toggleTemplateStatus(
            @PathVariable Long shiftId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_MANAGE
        );

        try {
            WorkShiftDto updated = shiftService.toggleShiftTemplateStatus(currentUser.getUserId(), shop.organizationId(), shiftId);
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Đã chuyển mẫu ca \"" + updated.name() + "\" sang trạng thái " + updated.status().getDisplayName() + "."
            );
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/shifts/templates";
    }

    @PostMapping("/assignments")
    public String assignShift(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @Valid @ModelAttribute("assignForm") ShiftAssignmentForm form,
            BindingResult bindingResult,
            @RequestParam(name = "view", defaultValue = "week") String viewMode,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_MANAGE
        );

        String redirectDate = form.getWorkDate() != null ? form.getWorkDate().toString() : LocalDate.now().toString();
        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Vui lòng chọn đầy đủ nhân viên, mẫu ca và ngày làm việc.");
            return "redirect:/shop/shifts?view=" + viewMode + "&date=" + redirectDate;
        }

        try {
            ShiftAssignmentDto assigned = shiftService.assignShift(currentUser.getUserId(), shop.organizationId(), form);
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Đã phân công " + assigned.shiftName() + " cho nhân viên " + assigned.employeeName() + "."
            );
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/shifts?view=" + viewMode + "&date=" + redirectDate;
    }

    @GetMapping("/assignments/{id}")
    public String viewAssignmentDetail(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_VIEW
        );

        ShiftAssignmentDto assignment = shiftService.getAssignmentDetail(currentUser.getUserId(), shop.organizationId(), id);
        boolean canManageShift = organizationAccessGuard.hasPermission(
                currentUser.getUserId(), shop.organizationId(), PermissionMatrix.SHIFT_MANAGE
        );

        List<EmployeeSummaryDto> activeEmployees = canManageShift
                ? employeeService.searchEmployees(currentUser.getUserId(), shop.organizationId(), EmploymentStatus.ACTIVE, null)
                : List.of();
        List<WorkShiftDto> activeShiftTemplates = canManageShift
                ? shiftService.listShiftTemplates(currentUser.getUserId(), shop.organizationId(), true)
                : List.of();

        ShiftAssignmentForm editForm = new ShiftAssignmentForm();
        editForm.setShiftId(assignment.shiftId());
        editForm.setEmployeeId(assignment.employeeId());
        editForm.setWorkDate(assignment.workDate());
        editForm.setNotes(assignment.notes());

        model.addAttribute("pageTitle", "Chi tiết ca làm việc – PawCare");
        model.addAttribute("workspace", shop);
        model.addAttribute("assignment", assignment);
        model.addAttribute("editForm", editForm);
        model.addAttribute("activeEmployees", activeEmployees);
        model.addAttribute("activeShiftTemplates", activeShiftTemplates);
        model.addAttribute("canManageShift", canManageShift);
        return "shift/detail";
    }

    @PostMapping("/assignments/{id}/change")
    public String changeAssignment(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @Valid @ModelAttribute("editForm") ShiftAssignmentForm form,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_MANAGE
        );

        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Vui lòng kiểm tra lại thông tin đổi ca.");
            return "redirect:/shop/shifts/assignments/" + id;
        }

        try {
            shiftService.changeShiftAssignment(currentUser.getUserId(), shop.organizationId(), id, form);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật lịch phân công ca.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/shifts/assignments/" + id;
    }

    @PostMapping("/assignments/{id}/start")
    public String startShift(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_MANAGE
        );

        try {
            shiftService.startShift(currentUser.getUserId(), shop.organizationId(), id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã bắt đầu ca làm việc.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/shifts/assignments/" + id;
    }

    @PostMapping("/assignments/{id}/complete")
    public String completeShift(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_MANAGE
        );

        try {
            shiftService.completeShift(currentUser.getUserId(), shop.organizationId(), id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã kết thúc ca làm việc.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/shifts/assignments/" + id;
    }

    @PostMapping("/assignments/{id}/cancel")
    public String cancelShift(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "reason", required = false) String reason,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_MANAGE
        );

        try {
            shiftService.cancelShift(currentUser.getUserId(), shop.organizationId(), id, reason);
            redirectAttributes.addFlashAttribute("successMessage", "Đã hủy ca làm việc.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/shifts/assignments/" + id;
    }

    @PostMapping("/assignments/{id}/absent")
    public String markAbsent(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "reason", required = false) String reason,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_MANAGE
        );

        try {
            shiftService.markAbsent(currentUser.getUserId(), shop.organizationId(), id, reason);
            redirectAttributes.addFlashAttribute("successMessage", "Đã đánh dấu nhân viên vắng mặt trong ca này.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/shifts/assignments/" + id;
    }

    private Optional<OrganizationContext> resolvePetShopOrRedirect(
            Long userId,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> ctxOpt = activeOrganizationResolver.resolve(userId, session);
        if (ctxOpt.isEmpty() || !ctxOpt.get().isPetShop()) {
            redirectAttributes.addFlashAttribute(
                    "warningMessage",
                    "Chức năng Ca làm việc chỉ khả dụng khi bạn đang làm việc tại một cửa hàng thú cưng."
            );
            return Optional.empty();
        }
        return ctxOpt;
    }
}
