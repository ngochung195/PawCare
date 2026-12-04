package com.pawcare.organization.controller;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.organization.dto.OrgOwnershipTransferViewDto;
import com.pawcare.organization.dto.OrganizationMemberDto;
import com.pawcare.organization.service.OrganizationOwnershipService;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Optional;

@Controller
public class OrgOwnershipController {

    private final ActiveOrganizationResolver activeOrganizationResolver;
    private final OrganizationAccessGuard organizationAccessGuard;
    private final OrganizationOwnershipService ownershipService;

    public OrgOwnershipController(
            ActiveOrganizationResolver activeOrganizationResolver,
            OrganizationAccessGuard organizationAccessGuard,
            OrganizationOwnershipService ownershipService
    ) {
        this.activeOrganizationResolver = activeOrganizationResolver;
        this.organizationAccessGuard = organizationAccessGuard;
        this.ownershipService = ownershipService;
    }

    @GetMapping("/workspace/ownership")
    public String viewOwnershipPage(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> ctxOpt = activeOrganizationResolver.resolve(currentUser.getUserId(), session);
        if (ctxOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute("warningMessage", "Hãy chọn một không gian làm việc trước.");
            return "redirect:/households";
        }

        OrganizationContext ctx = organizationAccessGuard.requirePermission(
                currentUser.getUserId(),
                ctxOpt.get().organizationId(),
                PermissionMatrix.ORG_MANAGE
        );

        List<OrganizationMemberDto> eligibleRecipients = ownershipService.listEligibleRecipients(
                currentUser.getUserId(), ctx.organizationId()
        );
        List<OrgOwnershipTransferViewDto> transfers = ownershipService.listOrganizationTransfers(
                currentUser.getUserId(), ctx.organizationId()
        );
        OrgOwnershipTransferViewDto activePending = transfers.stream()
                .filter(OrgOwnershipTransferViewDto::isPending)
                .findFirst()
                .orElse(null);

        String backUrl = ctx.isPetShop() ? "/shop/dashboard" : "/dashboard";
        String demotedRoleLabel = ctx.isPetShop() ? "Quản lý cửa hàng (SHOP_MANAGER)" : "Thành viên hộ gia đình (HH_MEMBER)";

        model.addAttribute("pageTitle", "Chuyển quyền sở hữu – " + ctx.organizationName() + " – PawCare");
        model.addAttribute("workspace", ctx);
        model.addAttribute("eligibleRecipients", eligibleRecipients);
        model.addAttribute("transfers", transfers);
        model.addAttribute("activePending", activePending);
        model.addAttribute("demotedRoleLabel", demotedRoleLabel);
        model.addAttribute("backUrl", backUrl);
        return "organization/ownership";
    }

    @PostMapping("/workspace/ownership/transfer")
    public String initiateTransfer(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "targetUserId", required = false) Long targetUserId,
            @RequestParam(name = "note", required = false) String note,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> ctxOpt = activeOrganizationResolver.resolve(currentUser.getUserId(), session);
        if (ctxOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute("warningMessage", "Không tìm thấy không gian làm việc đang hoạt động.");
            return "redirect:/households";
        }

        OrganizationContext ctx = organizationAccessGuard.requirePermission(
                currentUser.getUserId(),
                ctxOpt.get().organizationId(),
                PermissionMatrix.ORG_MANAGE
        );

        try {
            OrgOwnershipTransferViewDto created = ownershipService.initiateTransfer(
                    currentUser.getUserId(), ctx.organizationId(), targetUserId, note
            );
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Đã gửi yêu cầu chuyển quyền sở hữu tới " + created.toUserName()
                            + ". Quyền sở hữu chỉ chuyển sau khi người nhận xác nhận (hiệu lực 72 giờ)."
            );
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/workspace/ownership";
    }

    @PostMapping("/workspace/ownership/{id}/cancel")
    public String cancelTransfer(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> ctxOpt = activeOrganizationResolver.resolve(currentUser.getUserId(), session);
        if (ctxOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute("warningMessage", "Không tìm thấy không gian làm việc đang hoạt động.");
            return "redirect:/households";
        }

        OrganizationContext ctx = organizationAccessGuard.requirePermission(
                currentUser.getUserId(),
                ctxOpt.get().organizationId(),
                PermissionMatrix.ORG_MANAGE
        );

        try {
            ownershipService.cancelTransfer(currentUser.getUserId(), ctx.organizationId(), id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã hủy yêu cầu chuyển quyền sở hữu.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/workspace/ownership";
    }

    @PostMapping("/workspaces/ownership-transfers/{id}/accept")
    public String acceptTransfer(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        try {
            OrgOwnershipTransferViewDto accepted = ownershipService.acceptTransfer(currentUser.getUserId(), id);
            activeOrganizationResolver.setActiveOrganization(currentUser.getUserId(), accepted.organizationId(), session);
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Bạn đã chính thức trở thành Chủ sở hữu của " + accepted.organizationName() + "."
            );
            return accepted.organizationType().name().equals("PET_SHOP")
                    ? "redirect:/shop/dashboard"
                    : "redirect:/dashboard";
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/invitations";
        }
    }

    @PostMapping("/workspaces/ownership-transfers/{id}/reject")
    public String rejectTransfer(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            OrgOwnershipTransferViewDto rejected = ownershipService.rejectTransfer(currentUser.getUserId(), id);
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Đã từ chối tiếp nhận quyền sở hữu của " + rejected.organizationName() + "."
            );
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/invitations";
    }
}
