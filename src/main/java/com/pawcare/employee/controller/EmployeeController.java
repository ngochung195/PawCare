package com.pawcare.employee.controller;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.employee.dto.EmployeeDetailDto;
import com.pawcare.employee.dto.EmployeeForm;
import com.pawcare.employee.dto.EmployeeSummaryDto;
import com.pawcare.employee.entity.EmploymentStatus;
import com.pawcare.employee.service.EmployeeService;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.security.ActiveOrganizationResolver;
import com.pawcare.security.CustomUserDetails;
import com.pawcare.security.OrganizationAccessGuard;
import com.pawcare.security.OrganizationContext;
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

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Controller
@RequestMapping("/shop/employees")
public class EmployeeController {

    private static final List<String> JOB_TITLE_OPTIONS = List.of(
            "Nhân viên",
            "Quản lý cửa hàng",
            "Lễ tân & Tư vấn dịch vụ",
            "Chuyên viên cắt tỉa lông",
            "Kỹ thuật viên tắm vệ sinh & chăm sóc",
            "Bác sĩ / Kỹ thuật viên thú y",
            "Phụ việc chăm sóc thú cưng"
    );

    private final EmployeeService employeeService;
    private final ActiveOrganizationResolver activeOrganizationResolver;
    private final OrganizationAccessGuard organizationAccessGuard;

    public EmployeeController(
            EmployeeService employeeService,
            ActiveOrganizationResolver activeOrganizationResolver,
            OrganizationAccessGuard organizationAccessGuard
    ) {
        this.employeeService = employeeService;
        this.activeOrganizationResolver = activeOrganizationResolver;
        this.organizationAccessGuard = organizationAccessGuard;
    }

    @GetMapping
    public String listEmployees(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "status", required = false) EmploymentStatus status,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_VIEW
        );

        List<EmployeeSummaryDto> employees = employeeService.searchEmployees(
                currentUser.getUserId(), shop.organizationId(), status, keyword
        );
        boolean canManageEmployee = organizationAccessGuard.hasPermission(
                currentUser.getUserId(), shop.organizationId(), PermissionMatrix.EMPLOYEE_MANAGE
        );

        model.addAttribute("pageTitle", "Nhân viên – " + shop.organizationName() + " – PawCare");
        model.addAttribute("workspace", shop);
        model.addAttribute("employees", employees);
        model.addAttribute("keyword", keyword == null ? "" : keyword.trim());
        model.addAttribute("selectedStatus", status);
        model.addAttribute("statuses", EmploymentStatus.values());
        model.addAttribute("canManageEmployee", canManageEmployee);
        return "employee/list";
    }

    @GetMapping("/new")
    public String showCreateForm(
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
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );

        if (!model.containsAttribute("employeeForm")) {
            EmployeeForm defaultForm = new EmployeeForm();
            defaultForm.setJobTitle("Nhân viên");
            defaultForm.setHiredAt(LocalDate.now());
            model.addAttribute("employeeForm", defaultForm);
        }
        model.addAttribute("pageTitle", "Thêm nhân viên mới – " + shop.organizationName() + " – PawCare");
        model.addAttribute("workspace", shop);
        model.addAttribute("jobTitleOptions", JOB_TITLE_OPTIONS);
        model.addAttribute("isEdit", false);
        return "employee/form";
    }

    @PostMapping
    public String createEmployee(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @Valid @ModelAttribute("employeeForm") EmployeeForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );

        if (bindingResult.hasErrors()) {
            model.addAttribute("pageTitle", "Thêm nhân viên mới – " + shop.organizationName() + " – PawCare");
            model.addAttribute("workspace", shop);
            model.addAttribute("jobTitleOptions", JOB_TITLE_OPTIONS);
            model.addAttribute("isEdit", false);
            return "employee/form";
        }

        try {
            EmployeeDetailDto created = employeeService.createEmployee(currentUser.getUserId(), shop.organizationId(), form);
            redirectAttributes.addFlashAttribute("successMessage", "Đã thêm hồ sơ nhân viên " + created.fullName() + ".");
            return "redirect:/shop/employees/" + created.id();
        } catch (BusinessRuleException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            model.addAttribute("pageTitle", "Thêm nhân viên mới – " + shop.organizationName() + " – PawCare");
            model.addAttribute("workspace", shop);
            model.addAttribute("jobTitleOptions", JOB_TITLE_OPTIONS);
            model.addAttribute("isEdit", false);
            return "employee/form";
        }
    }

    @GetMapping("/{id}")
    public String viewEmployeeDetail(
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
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_VIEW
        );

        EmployeeDetailDto employee = employeeService.getEmployeeDetail(currentUser.getUserId(), shop.organizationId(), id);
        boolean canManageEmployee = organizationAccessGuard.hasPermission(
                currentUser.getUserId(), shop.organizationId(), PermissionMatrix.EMPLOYEE_MANAGE
        );

        model.addAttribute("pageTitle", employee.fullName() + " – Nhân viên – PawCare");
        model.addAttribute("workspace", shop);
        model.addAttribute("employee", employee);
        model.addAttribute("canManageEmployee", canManageEmployee);
        return "employee/detail";
    }

    @GetMapping("/{id}/edit")
    public String showEditForm(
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
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );

        EmployeeDetailDto employee = employeeService.getEmployeeDetail(currentUser.getUserId(), shop.organizationId(), id);
        if (employee.isResigned()) {
            redirectAttributes.addFlashAttribute("warningMessage", "Nhân viên đã nghỉ việc, không thể chỉnh sửa hồ sơ.");
            return "redirect:/shop/employees/" + id;
        }
        model.addAttribute("pageTitle", "Chỉnh sửa nhân viên – " + employee.fullName() + " – PawCare");
        model.addAttribute("workspace", shop);
        model.addAttribute("employeeForm", employee.toForm());
        model.addAttribute("employeeId", employee.id());
        model.addAttribute("jobTitleOptions", JOB_TITLE_OPTIONS);
        model.addAttribute("isEdit", true);
        return "employee/form";
    }

    @PostMapping("/{id}/edit")
    public String updateEmployee(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @Valid @ModelAttribute("employeeForm") EmployeeForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );

        if (bindingResult.hasErrors()) {
            model.addAttribute("pageTitle", "Chỉnh sửa nhân viên – PawCare");
            model.addAttribute("workspace", shop);
            model.addAttribute("employeeId", id);
            model.addAttribute("jobTitleOptions", JOB_TITLE_OPTIONS);
            model.addAttribute("isEdit", true);
            return "employee/form";
        }

        try {
            employeeService.updateEmployee(currentUser.getUserId(), shop.organizationId(), id, form);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật hồ sơ nhân viên.");
            return "redirect:/shop/employees/" + id;
        } catch (BusinessRuleException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            model.addAttribute("pageTitle", "Chỉnh sửa nhân viên – PawCare");
            model.addAttribute("workspace", shop);
            model.addAttribute("employeeId", id);
            model.addAttribute("jobTitleOptions", JOB_TITLE_OPTIONS);
            model.addAttribute("isEdit", true);
            return "employee/form";
        }
    }

    @PostMapping("/{id}/link-user")
    public String linkUser(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam("userEmail") String userEmail,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );

        try {
            employeeService.linkUserByEmail(currentUser.getUserId(), shop.organizationId(), id, userEmail);
            redirectAttributes.addFlashAttribute("successMessage", "Đã liên kết tài khoản PawCare cho nhân viên.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/employees/" + id;
    }

    @PostMapping("/{id}/unlink-user")
    public String unlinkUser(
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
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );

        try {
            employeeService.unlinkUser(currentUser.getUserId(), shop.organizationId(), id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã gỡ liên kết tài khoản khỏi hồ sơ nhân viên.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/employees/" + id;
    }

    @PostMapping("/{id}/status")
    public String changeStatus(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam("status") EmploymentStatus status,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );

        try {
            employeeService.changeStatus(currentUser.getUserId(), shop.organizationId(), id, status);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật trạng thái nhân viên thành " + status.getDisplayName() + ".");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/employees/" + id;
    }

    @PostMapping("/{id}/resign")
    public String markResigned(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "resignedAt", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate resignedAt,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );

        try {
            employeeService.markResigned(currentUser.getUserId(), shop.organizationId(), id, resignedAt);
            redirectAttributes.addFlashAttribute("successMessage", "Đã đánh dấu nhân viên nghỉ việc và bảo toàn toàn bộ lịch sử công việc.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/employees/" + id;
    }

    @PostMapping("/{id}/delete")
    public String deleteEmployee(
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
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );

        try {
            employeeService.deleteEmployee(currentUser.getUserId(), shop.organizationId(), id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa hồ sơ nhân viên.");
            return "redirect:/shop/employees";
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/shop/employees/" + id;
        }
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
                    "Chức năng Quản lý nhân viên chỉ khả dụng khi bạn đang làm việc tại một cửa hàng thú cưng."
            );
            return Optional.empty();
        }
        return ctxOpt;
    }
}
