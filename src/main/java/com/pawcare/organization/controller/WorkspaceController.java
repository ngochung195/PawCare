package com.pawcare.organization.controller;

import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.security.ActiveOrganizationResolver;
import com.pawcare.security.CustomUserDetails;
import com.pawcare.security.OrganizationContext;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/workspaces")
public class WorkspaceController {

    private final ActiveOrganizationResolver activeOrganizationResolver;

    public WorkspaceController(ActiveOrganizationResolver activeOrganizationResolver) {
        this.activeOrganizationResolver = activeOrganizationResolver;
    }

    @PostMapping("/switch")
    public String switchWorkspace(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @RequestParam("organizationId") Long organizationId,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        // Strictly verifies ACTIVE membership and ACTIVE organization in DB; throws 403 if unauthorized
        OrganizationContext switched = activeOrganizationResolver.setActiveOrganization(
                currentUser.getUserId(), organizationId, session
        );

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "Đã chuyển sang không gian làm việc: " + switched.organizationName()
        );

        if (switched.organizationType() == OrganizationType.PET_SHOP) {
            return "redirect:/shop/dashboard";
        }
        return "redirect:/dashboard";
    }
}
