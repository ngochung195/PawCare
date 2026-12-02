package com.pawcare.admin.controller;

import com.pawcare.admin.dto.AdminHouseholdDetailDto;
import com.pawcare.admin.dto.AdminHouseholdListItemDto;
import com.pawcare.admin.service.AdminHouseholdService;
import com.pawcare.household.entity.HouseholdStatus;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
@RequestMapping("/admin/households")
@PreAuthorize("hasRole('ADMIN')")
public class AdminHouseholdController {

    private final AdminHouseholdService adminHouseholdService;

    public AdminHouseholdController(AdminHouseholdService adminHouseholdService) {
        this.adminHouseholdService = adminHouseholdService;
    }

    @GetMapping
    public String listHouseholds(
            @RequestParam(name = "q", required = false) String keyword,
            @RequestParam(name = "ownerId", required = false) Long ownerId,
            @RequestParam(name = "status", required = false) HouseholdStatus status,
            @RequestParam(name = "sort", defaultValue = "id_asc") String sort,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "10") int size,
            Model model
    ) {
        Page<AdminHouseholdListItemDto> householdsPage = adminHouseholdService.searchHouseholds(
                keyword, ownerId, status, sort, page, size
        );

        model.addAttribute("pageTitle", "Quản lý hộ gia đình – PawCare Admin");
        model.addAttribute("householdsPage", householdsPage);
        model.addAttribute("households", householdsPage.getContent());
        model.addAttribute("keyword", keyword == null ? "" : keyword);
        model.addAttribute("selectedOwnerId", ownerId);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("selectedSort", sort);
        model.addAttribute("ownerOptions", adminHouseholdService.listOwnerOptions());
        model.addAttribute("statusOptions", HouseholdStatus.values());
        return "admin/households";
    }

    @GetMapping("/{id}")
    public String viewHouseholdDetail(
            @PathVariable Long id,
            Model model
    ) {
        AdminHouseholdDetailDto householdDetail = adminHouseholdService.getHouseholdDetail(id);
        model.addAttribute("pageTitle", "Chi tiết hộ gia đình #" + householdDetail.id() + " – PawCare Admin");
        model.addAttribute("household", householdDetail);
        return "admin/household-detail";
    }
}
