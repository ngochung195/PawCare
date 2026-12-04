package com.pawcare.organization.controller;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.organization.dto.CreateInviteCodeForm;
import com.pawcare.organization.dto.OrgInviteCodeViewDto;
import com.pawcare.organization.service.OrgInviteCodeService;
import com.pawcare.rbac.entity.Role;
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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

@Controller
@RequestMapping("/workspace/invite-codes")
public class OrgInviteCodeController {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final ActiveOrganizationResolver activeOrganizationResolver;
    private final OrganizationAccessGuard organizationAccessGuard;
    private final OrgInviteCodeService inviteCodeService;

    public OrgInviteCodeController(
            ActiveOrganizationResolver activeOrganizationResolver,
            OrganizationAccessGuard organizationAccessGuard,
            OrgInviteCodeService inviteCodeService
    ) {
        this.activeOrganizationResolver = activeOrganizationResolver;
        this.organizationAccessGuard = organizationAccessGuard;
        this.inviteCodeService = inviteCodeService;
    }

    @GetMapping
    public String listInviteCodes(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> ctxOpt = activeOrganizationResolver.resolve(currentUser.getUserId(), session);
        if (ctxOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute(
                    "warningMessage",
                    "Hãy chọn hoặc tạo một không gian làm việc trước khi quản lý mã mời."
            );
            return "redirect:/households";
        }

        OrganizationContext ctx = organizationAccessGuard.requirePermission(
                currentUser.getUserId(),
                ctxOpt.get().organizationId(),
                PermissionMatrix.MEMBER_MANAGE
        );

        populatePageModel(currentUser.getUserId(), ctx, model);
        if (!model.containsAttribute("inviteForm")) {
            model.addAttribute("inviteForm", new CreateInviteCodeForm());
        }
        return "organization/invite-codes";
    }

    @PostMapping
    public String createInviteCode(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @Valid @ModelAttribute("inviteForm") CreateInviteCodeForm form,
            BindingResult bindingResult,
            Model model,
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

        if (bindingResult.hasErrors()) {
            populatePageModel(currentUser.getUserId(), ctx, model);
            return "organization/invite-codes";
        }

        Instant expiresAt = (form.getExpiresAt() != null)
                ? form.getExpiresAt().atZone(APP_ZONE).toInstant()
                : null;

        try {
            OrgInviteCodeViewDto created = inviteCodeService.createInviteCode(
                    currentUser.getUserId(),
                    ctx.organizationId(),
                    form.getDefaultRoleId(),
                    form.getMaxUses(),
                    expiresAt
            );
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Đã tạo mã mời mới: " + created.code() + " (" + created.defaultRoleName() + ")."
            );
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/workspace/invite-codes";
    }

    @PostMapping("/{id}/revoke")
    public String revokeInviteCode(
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
            OrgInviteCodeViewDto revoked = inviteCodeService.revokeCode(
                    currentUser.getUserId(), ctx.organizationId(), id
            );
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Đã vô hiệu hóa mã mời " + revoked.code() + "."
            );
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/workspace/invite-codes";
    }

    private void populatePageModel(Long userId, OrganizationContext ctx, Model model) {
        List<Role> assignableRoles = inviteCodeService.listAssignableRoles(userId, ctx.organizationId());
        List<OrgInviteCodeViewDto> inviteCodes = inviteCodeService.listCodes(userId, ctx.organizationId());
        String backUrl = ctx.isPetShop() ? "/shop/dashboard" : "/dashboard";

        model.addAttribute("pageTitle", "Quản lý mã mời – " + ctx.organizationName() + " – PawCare");
        model.addAttribute("workspace", ctx);
        model.addAttribute("assignableRoles", assignableRoles);
        model.addAttribute("inviteCodes", inviteCodes);
        model.addAttribute("backUrl", backUrl);
    }
}
