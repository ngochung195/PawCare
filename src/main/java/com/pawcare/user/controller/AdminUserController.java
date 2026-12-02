package com.pawcare.user.controller;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.security.CustomUserDetails;
import com.pawcare.user.dto.UserProfileDto;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.service.UserService;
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

    private final UserService userService;

    public AdminUserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public String listUsers(
            @AuthenticationPrincipal CustomUserDetails currentAdmin,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "10") int size,
            Model model) {
        Page<UserProfileDto> usersPage = userService.listUsersPage(page, size);
        model.addAttribute("pageTitle", "Quản trị người dùng – PawCare");
        model.addAttribute("usersPage", usersPage);
        model.addAttribute("users", usersPage.getContent());
        model.addAttribute("currentAdminId", currentAdmin.getUserId());
        return "admin/users";
    }

    @PostMapping("/{id}/lock")
    public String lockUser(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentAdmin,
            RedirectAttributes redirectAttributes) {
        try {
            userService.updateUserStatus(id, currentAdmin.getUserId(), UserStatus.LOCKED);
            redirectAttributes.addFlashAttribute("successMessage", "Đã khóa tài khoản người dùng.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/{id}/unlock")
    public String unlockUser(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentAdmin,
            RedirectAttributes redirectAttributes) {
        userService.updateUserStatus(id, currentAdmin.getUserId(), UserStatus.ACTIVE);
        redirectAttributes.addFlashAttribute("successMessage", "Đã mở khóa tài khoản người dùng.");
        return "redirect:/admin/users";
    }
}
