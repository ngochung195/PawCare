package com.pawcare.user.controller;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.storage.LocalFileStorageService;
import com.pawcare.security.CustomUserDetails;
import com.pawcare.user.dto.ChangePasswordForm;
import com.pawcare.user.dto.ProfileUpdateForm;
import com.pawcare.user.dto.UserProfileDto;
import com.pawcare.user.service.UserService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/profile")
public class ProfileController {

    private final UserService userService;
    private final LocalFileStorageService fileStorageService;

    public ProfileController(UserService userService, LocalFileStorageService fileStorageService) {
        this.userService = userService;
        this.fileStorageService = fileStorageService;
    }

    @GetMapping
    public String viewProfile(@AuthenticationPrincipal CustomUserDetails currentUser, Model model) {
        UserProfileDto profile = userService.getProfileById(currentUser.getUserId());
        model.addAttribute("pageTitle", "Hồ sơ cá nhân – PawCare");
        model.addAttribute("profile", profile);
        model.addAttribute("profileForm", profile.toUpdateForm());
        return "profile/index";
    }

    @PostMapping
    public String updateProfile(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @Valid @ModelAttribute("profileForm") ProfileUpdateForm profileForm,
            BindingResult bindingResult,
            @RequestParam(name = "avatarFile", required = false) MultipartFile avatarFile,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        if (avatarFile != null && !avatarFile.isEmpty()) {
            try {
                String storedAvatarUrl = fileStorageService.storeImage(avatarFile, "avatars");
                profileForm.setAvatarUrl(storedAvatarUrl);
            } catch (BusinessRuleException ex) {
                bindingResult.rejectValue("avatarUrl", "invalid.avatarFile", ex.getMessage());
            }
        }

        if (bindingResult.hasErrors()) {
            UserProfileDto profile = userService.getProfileById(currentUser.getUserId());
            model.addAttribute("pageTitle", "Hồ sơ cá nhân – PawCare");
            model.addAttribute("profile", profile);
            return "profile/index";
        }

        userService.updateProfile(currentUser.getUserId(), profileForm);
        redirectAttributes.addFlashAttribute("successMessage", "Cập nhật thông tin cá nhân thành công.");
        return "redirect:/profile";
    }

    @GetMapping("/password")
    public String showChangePasswordPage(@AuthenticationPrincipal CustomUserDetails currentUser, Model model) {
        UserProfileDto profile = userService.getProfileById(currentUser.getUserId());
        model.addAttribute("pageTitle", "Đổi mật khẩu – PawCare");
        model.addAttribute("profile", profile);
        model.addAttribute("changePasswordForm", new ChangePasswordForm());
        return "profile/change-password";
    }

    @PostMapping("/password")
    public String changePassword(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @Valid @ModelAttribute("changePasswordForm") ChangePasswordForm changePasswordForm,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        if (bindingResult.hasErrors()) {
            UserProfileDto profile = userService.getProfileById(currentUser.getUserId());
            model.addAttribute("pageTitle", "Đổi mật khẩu – PawCare");
            model.addAttribute("profile", profile);
            return "profile/change-password";
        }

        try {
            userService.changePassword(currentUser.getUserId(), changePasswordForm);
        } catch (BusinessRuleException ex) {
            bindingResult.reject("password.change.error", ex.getMessage());
            UserProfileDto profile = userService.getProfileById(currentUser.getUserId());
            model.addAttribute("pageTitle", "Đổi mật khẩu – PawCare");
            model.addAttribute("profile", profile);
            return "profile/change-password";
        }

        redirectAttributes.addFlashAttribute("successMessage", "Đổi mật khẩu thành công.");
        return "redirect:/profile/password";
    }
}
