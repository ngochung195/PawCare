package com.pawcare.admin.controller;

import com.pawcare.admin.service.AdminCatalogService;
import com.pawcare.catalog.entity.CatalogAudienceScope;
import com.pawcare.catalog.entity.CatalogItemStatus;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.security.CustomUserDetails;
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

import java.math.BigDecimal;

@Controller
@RequestMapping("/admin/catalog")
@PreAuthorize("hasRole('ADMIN')")
public class AdminCatalogController {

    private final AdminCatalogService adminCatalogService;

    public AdminCatalogController(AdminCatalogService adminCatalogService) {
        this.adminCatalogService = adminCatalogService;
    }

    @GetMapping
    public String listSystemCatalogs(
            @RequestParam(name = "audienceScope", required = false) CatalogAudienceScope audienceScope,
            @RequestParam(name = "status", required = false) CatalogItemStatus status,
            @RequestParam(name = "keyword", required = false) String keyword,
            Model model
    ) {
        model.addAttribute("pageTitle", "Danh mục dịch vụ hệ thống – PawCare Admin");
        model.addAttribute("catalogs", adminCatalogService.listSystemCatalogs(audienceScope, status, keyword));
        model.addAttribute("selectedScope", audienceScope);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("keyword", keyword == null ? "" : keyword);
        model.addAttribute("scopeOptions", CatalogAudienceScope.values());
        model.addAttribute("statusOptions", CatalogItemStatus.values());
        return "admin/catalog";
    }

    @PostMapping("/create")
    public String createCatalog(
            @RequestParam("code") String code,
            @RequestParam("name") String name,
            @RequestParam(name = "description", required = false) String description,
            @RequestParam(name = "defaultDurationMinutes", defaultValue = "30") Integer durationMinutes,
            @RequestParam(name = "basePrice", defaultValue = "0") BigDecimal basePrice,
            @RequestParam(name = "audienceScope", defaultValue = "BOTH") CatalogAudienceScope audienceScope,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            var saved = adminCatalogService.createSystemCatalog(
                    currentUser.getUserId(), code, name, description, durationMinutes, basePrice, audienceScope
            );
            redirectAttributes.addFlashAttribute("successMessage", "Đã tạo dịch vụ hệ thống \"" + saved.getName() + "\".");
            return "redirect:/admin/catalog/" + saved.getId();
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/admin/catalog";
        }
    }

    @GetMapping("/{id}")
    public String viewCatalogDetail(@PathVariable Long id, Model model) {
        AdminCatalogService.SystemCatalogDetailDto catalog = adminCatalogService.getSystemCatalogDetail(id);
        model.addAttribute("pageTitle", catalog.name() + " – Danh mục hệ thống");
        model.addAttribute("catalog", catalog);
        model.addAttribute("scopeOptions", CatalogAudienceScope.values());
        return "admin/catalog-detail";
    }

    @PostMapping("/{id}/update")
    public String updateCatalog(
            @PathVariable Long id,
            @RequestParam("code") String code,
            @RequestParam("name") String name,
            @RequestParam(name = "description", required = false) String description,
            @RequestParam(name = "defaultDurationMinutes", defaultValue = "30") Integer durationMinutes,
            @RequestParam(name = "basePrice", defaultValue = "0") BigDecimal basePrice,
            @RequestParam(name = "audienceScope", required = false) CatalogAudienceScope audienceScope,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            adminCatalogService.updateSystemCatalog(
                    currentUser.getUserId(), id, code, name, description, durationMinutes, basePrice, audienceScope
            );
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật dịch vụ hệ thống (không ảnh hưởng lịch hẹn cũ).");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/catalog/" + id;
    }

    @PostMapping("/{id}/toggle-status")
    public String toggleCatalogStatus(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            var updated = adminCatalogService.toggleSystemCatalogStatus(currentUser.getUserId(), id);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã chuyển trạng thái dịch vụ sang " + updated.getStatus().getDisplayName() + ".");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/catalog/" + id;
    }

    @PostMapping("/{id}/delete")
    public String deleteCatalog(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            adminCatalogService.deleteSystemCatalog(currentUser.getUserId(), id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa dịch vụ hệ thống thành công.");
            return "redirect:/admin/catalog";
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/admin/catalog/" + id;
        }
    }

    @PostMapping("/{id}/steps/add")
    public String addStep(
            @PathVariable Long id,
            @RequestParam("title") String title,
            @RequestParam(name = "instructions", required = false) String instructions,
            @RequestParam(name = "estimatedMinutes", defaultValue = "5") Integer estimatedMinutes,
            @RequestParam(name = "requirePhoto", defaultValue = "false") boolean requirePhoto,
            RedirectAttributes redirectAttributes
    ) {
        try {
            adminCatalogService.addStepTemplate(id, title, instructions, estimatedMinutes, requirePhoto);
            redirectAttributes.addFlashAttribute("successMessage", "Đã thêm bước mẫu mới.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/catalog/" + id;
    }

    @PostMapping("/{id}/steps/{stepId}/update")
    public String updateStep(
            @PathVariable Long id,
            @PathVariable Long stepId,
            @RequestParam("title") String title,
            @RequestParam(name = "instructions", required = false) String instructions,
            @RequestParam(name = "estimatedMinutes", defaultValue = "5") Integer estimatedMinutes,
            @RequestParam(name = "requirePhoto", defaultValue = "false") boolean requirePhoto,
            RedirectAttributes redirectAttributes
    ) {
        try {
            adminCatalogService.updateStepTemplate(id, stepId, title, instructions, estimatedMinutes, requirePhoto);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật bước mẫu.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/catalog/" + id;
    }

    @PostMapping("/{id}/steps/{stepId}/move")
    public String moveStep(
            @PathVariable Long id,
            @PathVariable Long stepId,
            @RequestParam("direction") String direction,
            RedirectAttributes redirectAttributes
    ) {
        adminCatalogService.moveStepTemplate(id, stepId, direction);
        redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật thứ tự bước mẫu.");
        return "redirect:/admin/catalog/" + id;
    }

    @PostMapping("/{id}/steps/{stepId}/delete")
    public String deleteStep(
            @PathVariable Long id,
            @PathVariable Long stepId,
            RedirectAttributes redirectAttributes
    ) {
        adminCatalogService.deleteStepTemplate(id, stepId);
        redirectAttributes.addFlashAttribute("successMessage", "Đã xóa bước mẫu.");
        return "redirect:/admin/catalog/" + id;
    }
}
