package com.pawcare.organization.controller;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.organization.dto.OrgJoinRequestViewDto;
import com.pawcare.organization.dto.SubmitJoinRequestForm;
import com.pawcare.organization.service.OrgJoinRequestService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Optional;

@Controller
public class OrgJoinRequestController {

    private final OrgJoinRequestService joinRequestService;
    private final ActiveOrganizationResolver activeOrganizationResolver;
    private final OrganizationAccessGuard organizationAccessGuard;

    public OrgJoinRequestController(
            OrgJoinRequestService joinRequestService,
            ActiveOrganizationResolver activeOrganizationResolver,
            OrganizationAccessGuard organizationAccessGuard
    ) {
        this.joinRequestService = joinRequestService;
        this.activeOrganizationResolver = activeOrganizationResolver;
        this.organizationAccessGuard = organizationAccessGuard;
    }

    // ==================== USER SIDE: SUBMIT & TRACK OWN JOIN REQUESTS ====================

    @GetMapping("/workspaces/join")
    public String showJoinForm(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            Model model
    ) {
        if (!model.containsAttribute("joinForm")) {
            model.addAttribute("joinForm", new SubmitJoinRequestForm());
        }
        model.addAttribute("pageTitle", "Tham gia bằng mã mời – PawCare");
        model.addAttribute("myRequests", joinRequestService.listMyJoinRequests(currentUser.getUserId()));
        return "organization/join-workspace";
    }

    @PostMapping("/workspaces/join")
    public String submitJoinRequest(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @Valid @ModelAttribute("joinForm") SubmitJoinRequestForm form,
            BindingResult bindingResult,
            @RequestParam(name = "returnTo", required = false) String returnTo,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        String redirectTarget = "/invitations".equals(returnTo) ? "/invitations" : "/workspaces/join";
        if (bindingResult.hasErrors()) {
            if ("/invitations".equals(returnTo)) {
                redirectAttributes.addFlashAttribute("errorMessage", "Vui lòng nhập mã mời hoặc đường dẫn lời mời hợp lệ.");
                return "redirect:/invitations";
            }
            model.addAttribute("pageTitle", "Tham gia bằng mã mời – PawCare");
            model.addAttribute("myRequests", joinRequestService.listMyJoinRequests(currentUser.getUserId()));
            return "organization/join-workspace";
        }

        try {
            OrgJoinRequestViewDto created = joinRequestService.submitJoinRequest(
                    currentUser.getUserId(),
                    form.getCode(),
                    form.getMessage()
            );
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Đã gửi yêu cầu tham gia " + created.organizationName()
                            + ". Vui lòng chờ quản trị viên phê duyệt."
            );
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:" + redirectTarget;
    }

    @PostMapping("/workspaces/join/{id}/cancel")
    public String cancelMyRequest(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @RequestParam(name = "returnTo", required = false) String returnTo,
            RedirectAttributes redirectAttributes
    ) {
        String redirectTarget = "/invitations".equals(returnTo) ? "/invitations" : "/workspaces/join";
        try {
            joinRequestService.cancelMyRequest(currentUser.getUserId(), id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã hủy yêu cầu tham gia.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:" + redirectTarget;
    }

    // ==================== REVIEWER SIDE: LIST, VIEW DETAIL, APPROVE, REJECT ====================

    @GetMapping("/workspace/join-requests")
    public String listWorkspaceJoinRequests(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "selected", required = false) Long selectedId,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> ctxOpt = activeOrganizationResolver.resolve(currentUser.getUserId(), session);
        if (ctxOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute(
                    "warningMessage",
                    "Hãy chọn một không gian làm việc trước khi xem yêu cầu tham gia."
            );
            return "redirect:/households";
        }

        OrganizationContext ctx = organizationAccessGuard.requirePermission(
                currentUser.getUserId(),
                ctxOpt.get().organizationId(),
                PermissionMatrix.MEMBER_MANAGE
        );

        List<OrgJoinRequestViewDto> requests = joinRequestService.listOrganizationRequests(
                currentUser.getUserId(), ctx.organizationId()
        );
        OrgJoinRequestViewDto selected = null;
        if (selectedId != null) {
            selected = requests.stream()
                    .filter(r -> r.id().equals(selectedId))
                    .findFirst()
                    .orElse(null);
        } else if (!requests.isEmpty()) {
            selected = requests.get(0);
        }

        long pendingCount = requests.stream().filter(OrgJoinRequestViewDto::isPending).count();
        String backUrl = ctx.isPetShop() ? "/shop/dashboard" : "/dashboard";

        model.addAttribute("pageTitle", "Duyệt yêu cầu tham gia – " + ctx.organizationName() + " – PawCare");
        model.addAttribute("workspace", ctx);
        model.addAttribute("requests", requests);
        model.addAttribute("selectedRequest", selected);
        model.addAttribute("pendingCount", pendingCount);
        model.addAttribute("backUrl", backUrl);
        return "organization/join-requests";
    }

    @PostMapping("/workspace/join-requests/{id}/approve")
    public String approveJoinRequest(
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
                PermissionMatrix.MEMBER_MANAGE
        );

        try {
            OrgJoinRequestViewDto approved = joinRequestService.approveRequest(
                    currentUser.getUserId(), ctx.organizationId(), id
            );
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Đã duyệt yêu cầu của " + approved.requesterName()
                            + " với vai trò " + approved.defaultRoleName() + "."
            );
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/workspace/join-requests";
    }

    @PostMapping("/workspace/join-requests/{id}/reject")
    public String rejectJoinRequest(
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
                PermissionMatrix.MEMBER_MANAGE
        );

        try {
            OrgJoinRequestViewDto rejected = joinRequestService.rejectRequest(
                    currentUser.getUserId(), ctx.organizationId(), id
            );
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Đã từ chối yêu cầu tham gia của " + rejected.requesterName() + "."
            );
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/workspace/join-requests";
    }
}
