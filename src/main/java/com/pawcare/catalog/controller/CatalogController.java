package com.pawcare.catalog.controller;

import com.pawcare.catalog.dto.CatalogItemDto;
import com.pawcare.catalog.dto.CatalogItemForm;
import com.pawcare.catalog.dto.CatalogStepDto;
import com.pawcare.catalog.dto.CatalogStepForm;
import com.pawcare.catalog.entity.CatalogItemStatus;
import com.pawcare.catalog.service.CareTaskCatalogService;
import com.pawcare.catalog.service.CareTaskStepTemplateService;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.security.ActiveOrganizationResolver;
import com.pawcare.security.CustomUserDetails;
import com.pawcare.security.OrganizationAccessGuard;
import com.pawcare.security.OrganizationContext;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Controller
@RequestMapping("/shop/catalog")
public class CatalogController {

    private final CareTaskCatalogService catalogService;
    private final CareTaskStepTemplateService stepTemplateService;
    private final ActiveOrganizationResolver activeOrganizationResolver;
    private final OrganizationAccessGuard organizationAccessGuard;

    public CatalogController(
            CareTaskCatalogService catalogService,
            CareTaskStepTemplateService stepTemplateService,
            ActiveOrganizationResolver activeOrganizationResolver,
            OrganizationAccessGuard organizationAccessGuard
    ) {
        this.catalogService = catalogService;
        this.stepTemplateService = stepTemplateService;
        this.activeOrganizationResolver = activeOrganizationResolver;
        this.organizationAccessGuard = organizationAccessGuard;
    }

    @GetMapping
    public String listCatalog(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "scope", defaultValue = "ALL") String scope,
            @RequestParam(name = "status", required = false) CatalogItemStatus status,
            @RequestParam(name = "keyword", required = false) String keyword,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_VIEW
        );

        String normalizedScope = ("SYSTEM".equalsIgnoreCase(scope) || "ORGANIZATION".equalsIgnoreCase(scope))
                ? scope.toUpperCase(Locale.ROOT)
                : "ALL";
        List<CatalogItemDto> items = catalogService.searchCatalog(
                currentUser.getUserId(), shop.organizationId(), normalizedScope, status, keyword
        );
        boolean canManageCatalog = organizationAccessGuard.hasPermission(
                currentUser.getUserId(), shop.organizationId(), PermissionMatrix.CATALOG_MANAGE
        );

        model.addAttribute("pageTitle", "Danh mục dịch vụ – " + shop.organizationName() + " – PawCare");
        model.addAttribute("workspace", shop);
        model.addAttribute("items", items);
        model.addAttribute("selectedScope", normalizedScope);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("keyword", keyword == null ? "" : keyword.trim());
        model.addAttribute("statuses", CatalogItemStatus.values());
        model.addAttribute("canManageCatalog", canManageCatalog);
        return "catalog/list";
    }

    @GetMapping("/new")
    public String showCreateForm(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "fromSystemId", required = false) Long fromSystemId,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_MANAGE
        );

        CatalogItemDto systemSource = null;
        if (!model.containsAttribute("catalogForm")) {
            CatalogItemForm form = new CatalogItemForm();
            if (fromSystemId != null) {
                systemSource = catalogService.getCatalogDetail(currentUser.getUserId(), shop.organizationId(), fromSystemId);
                if (systemSource.isSystemCatalog()) {
                    form.setCode("SHOP-" + systemSource.code().replaceFirst("^SYS-", ""));
                    form.setName(systemSource.name());
                    form.setDescription(systemSource.description());
                    form.setDefaultDurationMinutes(systemSource.defaultDurationMinutes());
                    form.setBasePrice(systemSource.basePrice());
                } else {
                    systemSource = null;
                }
            }
            model.addAttribute("catalogForm", form);
        } else if (fromSystemId != null) {
            systemSource = catalogService.getCatalogDetail(currentUser.getUserId(), shop.organizationId(), fromSystemId);
        }

        model.addAttribute("pageTitle", (systemSource != null ? "Tùy chỉnh dịch vụ hệ thống" : "Thêm dịch vụ mới") + " – PawCare");
        model.addAttribute("workspace", shop);
        model.addAttribute("systemSource", systemSource);
        model.addAttribute("isEdit", false);
        return "catalog/form";
    }

    @PostMapping
    public String createCatalogItem(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "fromSystemId", required = false) Long fromSystemId,
            @Valid @ModelAttribute("catalogForm") CatalogItemForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_MANAGE
        );

        if (bindingResult.hasErrors()) {
            CatalogItemDto systemSource = fromSystemId != null
                    ? catalogService.getCatalogDetail(currentUser.getUserId(), shop.organizationId(), fromSystemId)
                    : null;
            model.addAttribute("pageTitle", "Thêm dịch vụ mới – PawCare");
            model.addAttribute("workspace", shop);
            model.addAttribute("systemSource", systemSource);
            model.addAttribute("isEdit", false);
            return "catalog/form";
        }

        try {
            CatalogItemDto created = (fromSystemId != null)
                    ? catalogService.customizeFromSystemCatalog(currentUser.getUserId(), shop.organizationId(), fromSystemId, form)
                    : catalogService.createOrganizationCatalog(currentUser.getUserId(), shop.organizationId(), form);
            redirectAttributes.addFlashAttribute("successMessage", "Đã thêm dịch vụ \"" + created.name() + "\" vào danh mục cửa hàng.");
            return "redirect:/shop/catalog/" + created.id();
        } catch (BusinessRuleException ex) {
            CatalogItemDto systemSource = fromSystemId != null
                    ? catalogService.getCatalogDetail(currentUser.getUserId(), shop.organizationId(), fromSystemId)
                    : null;
            model.addAttribute("errorMessage", ex.getMessage());
            model.addAttribute("pageTitle", "Thêm dịch vụ mới – PawCare");
            model.addAttribute("workspace", shop);
            model.addAttribute("systemSource", systemSource);
            model.addAttribute("isEdit", false);
            return "catalog/form";
        }
    }

    @GetMapping("/{id}")
    public String viewCatalogDetail(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_VIEW
        );

        CatalogItemDto item = catalogService.getCatalogDetail(currentUser.getUserId(), shop.organizationId(), id);
        boolean canManageCatalog = organizationAccessGuard.hasPermission(
                currentUser.getUserId(), shop.organizationId(), PermissionMatrix.CATALOG_MANAGE
        );
        List<CatalogStepDto> steps = stepTemplateService.getEffectiveSteps(
                currentUser.getUserId(), shop.organizationId(), id
        );
        boolean isInheritingSteps = stepTemplateService.isInheritingParentSteps(shop.organizationId(), id);

        model.addAttribute("pageTitle", item.name() + " – Dịch vụ – PawCare");
        model.addAttribute("workspace", shop);
        model.addAttribute("item", item);
        model.addAttribute("steps", steps);
        model.addAttribute("isInheritingSteps", isInheritingSteps);
        model.addAttribute("stepForm", new CatalogStepForm());
        model.addAttribute("canManageCatalog", canManageCatalog);
        return "catalog/detail";
    }

    @GetMapping("/{id}/edit")
    public String showEditForm(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_MANAGE
        );

        CatalogItemDto item = catalogService.getCatalogDetail(currentUser.getUserId(), shop.organizationId(), id);
        if (item.isSystemCatalog()) {
            redirectAttributes.addFlashAttribute(
                    "warningMessage",
                    "Không thể sửa trực tiếp dịch vụ hệ thống. Bạn có thể tùy chỉnh thành dịch vụ riêng cho cửa hàng."
            );
            return "redirect:/shop/catalog/new?fromSystemId=" + id;
        }

        model.addAttribute("pageTitle", "Chỉnh sửa dịch vụ – " + item.name() + " – PawCare");
        model.addAttribute("workspace", shop);
        model.addAttribute("catalogForm", item.toForm());
        model.addAttribute("catalogId", item.id());
        model.addAttribute("isEdit", true);
        return "catalog/form";
    }

    @PostMapping("/{id}/edit")
    public String updateCatalogItem(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @Valid @ModelAttribute("catalogForm") CatalogItemForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_MANAGE
        );

        if (bindingResult.hasErrors()) {
            model.addAttribute("pageTitle", "Chỉnh sửa dịch vụ – PawCare");
            model.addAttribute("workspace", shop);
            model.addAttribute("catalogId", id);
            model.addAttribute("isEdit", true);
            return "catalog/form";
        }

        try {
            catalogService.updateOrganizationCatalog(currentUser.getUserId(), shop.organizationId(), id, form);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật dịch vụ thành công.");
            return "redirect:/shop/catalog/" + id;
        } catch (BusinessRuleException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            model.addAttribute("pageTitle", "Chỉnh sửa dịch vụ – PawCare");
            model.addAttribute("workspace", shop);
            model.addAttribute("catalogId", id);
            model.addAttribute("isEdit", true);
            return "catalog/form";
        }
    }

    @PostMapping("/{id}/toggle")
    public String toggleCatalogStatus(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_MANAGE
        );

        try {
            CatalogItemDto updated = catalogService.toggleOrganizationCatalogStatus(currentUser.getUserId(), shop.organizationId(), id);
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Đã chuyển dịch vụ \"" + updated.name() + "\" sang trạng thái " + updated.status().getDisplayName() + "."
            );
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/catalog/" + id;
    }

    @PostMapping("/{id}/delete")
    public String deleteCatalogItem(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_MANAGE
        );

        try {
            catalogService.deleteOrganizationCatalog(currentUser.getUserId(), shop.organizationId(), id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa dịch vụ khỏi danh mục cửa hàng.");
            return "redirect:/shop/catalog";
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/shop/catalog/" + id;
        }
    }

    @PostMapping("/{id}/steps/fork")
    public String forkInheritedSteps(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_MANAGE
        );

        try {
            stepTemplateService.forkInheritedStepsForCustomization(currentUser.getUserId(), shop.organizationId(), id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã tạo bộ bước tùy chỉnh riêng cho cửa hàng (không ảnh hưởng dịch vụ hệ thống).");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/catalog/" + id;
    }

    @PostMapping("/{id}/steps")
    public String addStep(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @Valid @ModelAttribute("stepForm") CatalogStepForm stepForm,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_MANAGE
        );

        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Vui lòng kiểm tra lại thông tin bước thực hiện.");
            return "redirect:/shop/catalog/" + id;
        }

        try {
            stepTemplateService.addStep(currentUser.getUserId(), shop.organizationId(), id, stepForm);
            redirectAttributes.addFlashAttribute("successMessage", "Đã thêm bước thực hiện mới.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/catalog/" + id;
    }

    @PostMapping("/{id}/steps/{stepId}/edit")
    public String updateStep(
            @PathVariable Long id,
            @PathVariable Long stepId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @Valid @ModelAttribute CatalogStepForm stepForm,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_MANAGE
        );

        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Vui lòng kiểm tra lại thông tin bước cần cập nhật.");
            return "redirect:/shop/catalog/" + id;
        }

        try {
            stepTemplateService.updateStep(currentUser.getUserId(), shop.organizationId(), id, stepId, stepForm);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật bước thực hiện.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/catalog/" + id;
    }

    @PostMapping("/{id}/steps/{stepId}/move")
    public String moveStep(
            @PathVariable Long id,
            @PathVariable Long stepId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam("direction") String direction,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_MANAGE
        );

        try {
            stepTemplateService.moveStep(currentUser.getUserId(), shop.organizationId(), id, stepId, "up".equalsIgnoreCase(direction));
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/catalog/" + id;
    }

    @PostMapping("/{id}/steps/{stepId}/delete")
    public String deleteStep(
            @PathVariable Long id,
            @PathVariable Long stepId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_MANAGE
        );

        try {
            stepTemplateService.deleteStep(currentUser.getUserId(), shop.organizationId(), id, stepId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa bước thực hiện.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/catalog/" + id;
    }

    private Optional<OrganizationContext> resolvePetShopOrRedirect(
            Long userId,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> ctxOpt = activeOrganizationResolver.resolve(userId, session);
        if (ctxOpt.isEmpty() || !ctxOpt.get().isPetShop()) {
            redirectAttributes.addFlashAttribute(
                    "warningMessage",
                    "Chức năng Danh mục dịch vụ chỉ khả dụng khi bạn đang làm việc tại một cửa hàng thú cưng."
            );
            return Optional.empty();
        }
        return ctxOpt;
    }
}
