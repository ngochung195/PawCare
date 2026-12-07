package com.pawcare.admin.controller;

import com.pawcare.admin.dto.AdminUserDetailDto;
import com.pawcare.admin.dto.AdminUserListItemDto;
import com.pawcare.admin.service.AdminUserService;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.security.CustomUserDetails;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.UserStatus;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/users")
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserController {

    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    @GetMapping
    public String listUsers(
            @AuthenticationPrincipal CustomUserDetails currentAdmin,
            @RequestParam(name = "q", required = false) String keyword,
            @RequestParam(name = "role", required = false) SystemRole role,
            @RequestParam(name = "status", required = false) UserStatus status,
            @RequestParam(name = "sort", defaultValue = "id_asc") String sort,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "10") int size,
            Model model
    ) {
        Page<AdminUserListItemDto> usersPage = adminUserService.searchUsers(
                keyword, role, status, sort, page, size
        );

        model.addAttribute("pageTitle", "Quản lý người dùng – PawCare Admin");
        model.addAttribute("usersPage", usersPage);
        model.addAttribute("users", usersPage.getContent());
        model.addAttribute("currentAdminId", currentAdmin.getUserId());
        model.addAttribute("keyword", keyword == null ? "" : keyword);
        model.addAttribute("selectedRole", role);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("selectedSort", sort);
        model.addAttribute("roleOptions", SystemRole.values());
        model.addAttribute("statusOptions", UserStatus.values());
        return "admin/users";
    }

    @GetMapping("/{id}")
    public String viewUserDetail(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentAdmin,
            Model model
    ) {
        AdminUserDetailDto userDetail = adminUserService.getUserDetail(id);
        model.addAttribute("pageTitle", "Chi tiết người dùng #" + userDetail.id() + " – PawCare Admin");
        model.addAttribute("userDetail", userDetail);
        model.addAttribute("currentAdminId", currentAdmin.getUserId());
        return "admin/user-detail";
    }

    @PostMapping("/{id}/lock")
    public String lockUser(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentAdmin,
            @RequestParam(name = "returnTo", required = false) String returnTo,
            RedirectAttributes redirectAttributes
    ) {
        try {
            adminUserService.updateUserStatus(id, currentAdmin.getUserId(), UserStatus.LOCKED);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã khóa tài khoản người dùng. Phiên đăng nhập hiện tại (nếu có) sẽ bị vô hiệu hóa ngay.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return resolveRedirect(id, returnTo);
    }

    @PostMapping("/{id}/unlock")
    public String unlockUser(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentAdmin,
            @RequestParam(name = "returnTo", required = false) String returnTo,
            RedirectAttributes redirectAttributes
    ) {
        try {
            adminUserService.updateUserStatus(id, currentAdmin.getUserId(), UserStatus.ACTIVE);
            redirectAttributes.addFlashAttribute("successMessage", "Đã mở khóa tài khoản người dùng.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return resolveRedirect(id, returnTo);
    }

    @PostMapping("/{id}/role")
    public String updateUserRole(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentAdmin,
            @RequestParam(name = "role") SystemRole role,
            RedirectAttributes redirectAttributes
    ) {
        try {
            adminUserService.updateUserRole(id, currentAdmin.getUserId(), role);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã cập nhật vai trò hệ thống của tài khoản thành "
                            + (role == SystemRole.ADMIN ? "Quản trị viên (ADMIN)" : "Người dùng (USER)") + ".");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/users/" + id;
    }

    @PostMapping("/create")
    public String createUser(
            @AuthenticationPrincipal CustomUserDetails currentAdmin,
            @RequestParam("fullName") String fullName,
            @RequestParam("email") String email,
            @RequestParam(name = "phone", required = false) String phone,
            @RequestParam("password") String password,
            @RequestParam(name = "role", defaultValue = "USER") SystemRole role,
            RedirectAttributes redirectAttributes
    ) {
        try {
            var created = adminUserService.createUser(currentAdmin.getUserId(), fullName, email, phone, password, role);
            redirectAttributes.addFlashAttribute("successMessage", "Đã tạo tài khoản " + created.getEmail() + " thành công.");
            return "redirect:/admin/users/" + created.getId();
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/admin/users";
        }
    }

    @PostMapping("/{id}/update")
    public String updateUser(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentAdmin,
            @RequestParam("fullName") String fullName,
            @RequestParam(name = "email", required = false) String email,
            @RequestParam(name = "phone", required = false) String phone,
            @RequestParam(name = "newPassword", required = false) String newPassword,
            @RequestParam(name = "role", required = false) SystemRole role,
            @RequestParam(name = "status", required = false) UserStatus status,
            RedirectAttributes redirectAttributes
    ) {
        try {
            adminUserService.updateUserProfile(currentAdmin.getUserId(), id, fullName, email, phone, newPassword, role, status);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật đầy đủ thông tin người dùng thành công.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/users/" + id;
    }

    @PostMapping("/{id}/delete")
    public String deleteUser(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentAdmin,
            RedirectAttributes redirectAttributes
    ) {
        try {
            adminUserService.deleteUser(currentAdmin.getUserId(), id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa tài khoản người dùng thành công.");
            return "redirect:/admin/users";
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/admin/users/" + id;
        }
    }

    private String resolveRedirect(Long id, String returnTo) {
        if ("detail".equals(returnTo)) {
            return "redirect:/admin/users/" + id;
        }
        return "redirect:/admin/users";
    }
}
