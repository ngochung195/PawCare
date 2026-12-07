package com.pawcare.admin.controller;

import com.pawcare.admin.dto.AdminDashboardDto;
import com.pawcare.admin.service.AdminDashboardService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.util.List;

@Controller
@RequestMapping("/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminDashboardController {

    private final AdminDashboardService adminDashboardService;

    public AdminDashboardController(AdminDashboardService adminDashboardService) {
        this.adminDashboardService = adminDashboardService;
    }

    @GetMapping({"", "/"})
    public String viewDashboard(
            @RequestParam(name = "year", required = false) Integer year,
            Model model
    ) {
        AdminDashboardDto stats = adminDashboardService.getDashboardStats(year);
        AdminDashboardService.MultiOrgPlatformStats platformStats = adminDashboardService.getMultiOrgPlatformStats();
        int currentYear = LocalDate.now().getYear();

        model.addAttribute("pageTitle", "Admin Dashboard – PawCare");
        model.addAttribute("stats", stats);
        model.addAttribute("platformStats", platformStats);
        model.addAttribute("yearOptions", List.of(currentYear - 2, currentYear - 1, currentYear, currentYear + 1));
        return "admin/dashboard";
    }
}
