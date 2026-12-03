package com.pawcare.organization.controller;

import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.service.OrganizationService;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.security.ActiveOrganizationResolver;
import com.pawcare.security.CustomUserDetails;
import com.pawcare.security.OrganizationAccessGuard;
import com.pawcare.security.OrganizationContext;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Optional;

@Controller
@RequestMapping("/shop")
public class ShopDashboardController {

    private final ActiveOrganizationResolver activeOrganizationResolver;
    private final OrganizationAccessGuard organizationAccessGuard;
    private final OrganizationService organizationService;

    public ShopDashboardController(
            ActiveOrganizationResolver activeOrganizationResolver,
            OrganizationAccessGuard organizationAccessGuard,
            OrganizationService organizationService
    ) {
        this.activeOrganizationResolver = activeOrganizationResolver;
        this.organizationAccessGuard = organizationAccessGuard;
        this.organizationService = organizationService;
    }

    @GetMapping("/dashboard")
    public String viewShopDashboard(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> contextOpt = activeOrganizationResolver.resolve(
                currentUser.getUserId(), session
        );
        if (contextOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute(
                    "warningMessage",
                    "Bạn chưa tham gia không gian làm việc nào đang hoạt động."
            );
            return "redirect:/households";
        }

        OrganizationContext context = contextOpt.get();
        if (!context.isPetShop()) {
            redirectAttributes.addFlashAttribute(
                    "warningMessage",
                    "Không gian làm việc hiện tại không phải là Pet Shop. Hãy chuyển sang Workspace Pet Shop để truy cập."
            );
            return "redirect:/dashboard";
        }

        // Re-verify active membership & ORG_VIEW permission on backend guard
        OrganizationContext verified = organizationAccessGuard.requirePermission(
                currentUser.getUserId(),
                context.organizationId(),
                OrganizationType.PET_SHOP,
                PermissionMatrix.ORG_VIEW
        );
        OrganizationSummaryDto shop = organizationService.getById(verified.organizationId());

        model.addAttribute("pageTitle", shop.name() + " – Pet Shop Dashboard – PawCare");
        model.addAttribute("shop", shop);
        model.addAttribute("workspace", verified);
        return "shop/dashboard";
    }
}
