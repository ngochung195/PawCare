package com.pawcare.dashboard.controller;

import com.pawcare.dashboard.dto.DashboardDto;
import com.pawcare.dashboard.service.DashboardService;
import com.pawcare.household.dto.HouseholdSummaryDto;
import com.pawcare.household.service.HouseholdService;
import com.pawcare.security.ActiveHouseholdResolver;
import com.pawcare.security.CustomUserDetails;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Optional;

@Controller
@RequestMapping("/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;
    private final HouseholdService householdService;
    private final ActiveHouseholdResolver activeHouseholdResolver;

    public DashboardController(
            DashboardService dashboardService,
            HouseholdService householdService,
            ActiveHouseholdResolver activeHouseholdResolver
    ) {
        this.dashboardService = dashboardService;
        this.householdService = householdService;
        this.activeHouseholdResolver = activeHouseholdResolver;
    }

    @GetMapping
    public String viewDashboard(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "householdId", required = false) Long requestedHouseholdId,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Long targetHouseholdId;
        if (requestedHouseholdId != null) {
            targetHouseholdId = requestedHouseholdId;
        } else {
            Optional<Long> activeOpt = activeHouseholdResolver.resolveActiveHouseholdId(
                    currentUser.getUserId(), session
            );
            if (activeOpt.isEmpty()) {
                redirectAttributes.addFlashAttribute(
                        "warningMessage",
                        "Hãy tạo hoặc tham gia một hộ gia đình để xem bảng điều khiển tổng hợp."
                );
                return "redirect:/households";
            }
            targetHouseholdId = activeOpt.get();
        }

        // Enforces HouseholdAccessGuard strictly before loading any data
        DashboardDto dashboard = dashboardService.getDashboard(currentUser.getUserId(), targetHouseholdId);

        if (requestedHouseholdId != null) {
            activeHouseholdResolver.setActiveHouseholdId(currentUser.getUserId(), targetHouseholdId, session);
        }

        List<HouseholdSummaryDto> myHouseholds = householdService.listMyHouseholds(currentUser.getUserId());

        model.addAttribute("pageTitle", "Tổng quan – " + dashboard.household().name() + " – PawCare");
        model.addAttribute("dashboard", dashboard);
        model.addAttribute("myHouseholds", myHouseholds);
        return "dashboard/index";
    }
}
