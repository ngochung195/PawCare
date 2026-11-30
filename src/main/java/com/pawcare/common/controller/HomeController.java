package com.pawcare.common.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Temporary Phase 0 Home controller to verify Spring MVC + Thymeleaf rendering.
 */
@Controller
public class HomeController {

    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("pageTitle", "PawCare – Hành trình chăm sóc chung cho mọi thú cưng");
        return "public/home";
    }
}
