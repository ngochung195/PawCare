package com.pawcare.admin.controller;

import com.pawcare.admin.dto.AdminOrganizationDetailDto;
import com.pawcare.admin.dto.AdminOrganizationListItemDto;
import com.pawcare.admin.service.AdminOrganizationService;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.security.CustomUserDetails;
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
@RequestMapping("/admin/organizations")
@PreAuthorize("hasRole('ADMIN')")
public class AdminOrganizationController {

    private final AdminOrganizationService adminOrganizationService;

    public AdminOrganizationController(AdminOrganizationService adminOrganizationService) {
        this.adminOrganizationService = adminOrganizationService;
    }

    @GetMapping
    public String listOrganizations(
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "type", required = false) OrganizationType type,
            @RequestParam(name = "status", required = false) OrganizationStatus status,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "15") int size,
            Model model
    ) {
        Page<AdminOrganizationListItemDto> orgsPage = adminOrganizationService.searchOrganizations(
                keyword, type, status, page, size
        );
        model.addAttribute("pageTitle", "Quản lý tổ chức – PawCare Admin");
        model.addAttribute("orgsPage", orgsPage);
        model.addAttribute("organizations", orgsPage.getContent());
        model.addAttribute("keyword", keyword == null ? "" : keyword);
        model.addAttribute("selectedType", type);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("typeOptions", OrganizationType.values());
        model.addAttribute("statusOptions", OrganizationStatus.values());
        model.addAttribute("ownerOptions", adminOrganizationService.listActiveUsersForOwner());
        return "admin/organizations";
    }

    @PostMapping("/create")
    public String createOrganization(
            @RequestParam("ownerUserId") Long ownerUserId,
            @RequestParam("name") String name,
            @RequestParam(name = "code", required = false) String code,
            @RequestParam(name = "type", defaultValue = "PET_SHOP") OrganizationType type,
            @RequestParam(name = "phone", required = false) String phone,
            @RequestParam(name = "email", required = false) String email,
            @RequestParam(name = "address", required = false) String address,
            RedirectAttributes redirectAttributes
    ) {
        try {
            var created = adminOrganizationService.createOrganization(ownerUserId, name, code, type, phone, email, address);
            redirectAttributes.addFlashAttribute("successMessage", "Đã tạo tổ chức \"" + created.name() + "\" thành công.");
            return "redirect:/admin/organizations/" + created.id();
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/admin/organizations";
        }
    }

    @GetMapping("/{id}")
    public String viewOrganizationDetail(@PathVariable Long id, Model model) {
        AdminOrganizationDetailDto org = adminOrganizationService.getOrganizationDetail(id);
        model.addAttribute("pageTitle", org.name() + " – Quản lý tổ chức");
        model.addAttribute("org", org);
        return "admin/organization-detail";
    }

    @PostMapping("/{id}/lock")
    public String lockOrganization(
            @PathVariable Long id,
            @RequestParam(name = "reason", required = false) String reason,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            adminOrganizationService.lockOrganization(id, currentUser.getUserId(), reason);
            redirectAttributes.addFlashAttribute("successMessage", "Đã khóa tổ chức thành công.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/organizations/" + id;
    }

    @PostMapping("/{id}/unlock")
    public String unlockOrganization(
            @PathVariable Long id,
            @RequestParam(name = "reason", required = false) String reason,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            adminOrganizationService.unlockOrganization(id, currentUser.getUserId(), reason);
            redirectAttributes.addFlashAttribute("successMessage", "Đã mở khóa tổ chức thành công.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/organizations/" + id;
    }

    @PostMapping("/{id}/update")
    public String updateOrganization(
            @PathVariable Long id,
            @RequestParam("name") String name,
            @RequestParam(name = "phone", required = false) String phone,
            @RequestParam(name = "email", required = false) String email,
            @RequestParam(name = "address", required = false) String address,
            @RequestParam(name = "timezone", required = false) String timezone,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            adminOrganizationService.updateOrganization(id, currentUser.getUserId(), name, phone, email, address, timezone);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật thông tin tổ chức thành công.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/organizations/" + id;
    }

    @PostMapping("/{id}/delete")
    public String deleteOrganization(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            adminOrganizationService.deleteOrganization(id, currentUser.getUserId());
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa tổ chức thành công.");
            return "redirect:/admin/organizations";
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/admin/organizations/" + id;
        }
    }
}
