package com.pawcare.user.controller;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.user.dto.RegisterForm;
import com.pawcare.user.service.UserService;
import jakarta.validation.Valid;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class AuthController {

    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/login")
    public String showLoginPage(Authentication authentication, Model model) {
        if (isAuthenticated(authentication)) {
            return "redirect:/profile";
        }
        model.addAttribute("pageTitle", "Đăng nhập – PawCare");
        return "auth/login";
    }

    @GetMapping("/register")
    public String showRegisterPage(Authentication authentication, Model model) {
        if (isAuthenticated(authentication)) {
            return "redirect:/profile";
        }
        model.addAttribute("pageTitle", "Đăng ký tài khoản – PawCare");
        model.addAttribute("registerForm", new RegisterForm());
        return "auth/register";
    }

    @PostMapping("/register")
    public String register(
            @Valid @ModelAttribute("registerForm") RegisterForm registerForm,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("pageTitle", "Đăng ký tài khoản – PawCare");
            return "auth/register";
        }

        try {
            userService.register(registerForm);
        } catch (BusinessRuleException ex) {
            bindingResult.rejectValue("email", "duplicate.email", ex.getMessage());
            model.addAttribute("pageTitle", "Đăng ký tài khoản – PawCare");
            return "auth/register";
        }

        redirectAttributes.addFlashAttribute("successMessage", "Đăng ký tài khoản thành công. Vui lòng đăng nhập.");
        return "redirect:/login";
    }

    private boolean isAuthenticated(Authentication authentication) {
        return authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
    }
}
