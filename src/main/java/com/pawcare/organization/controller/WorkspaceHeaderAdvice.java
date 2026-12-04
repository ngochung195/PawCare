package com.pawcare.organization.controller;

import com.pawcare.organization.dto.UserOrganizationMembershipDto;
import com.pawcare.organization.entity.JoinRequestStatus;
import com.pawcare.organization.repository.OrgJoinRequestRepository;
import com.pawcare.organization.service.OrganizationMemberService;
import com.pawcare.rbac.service.PermissionCheckService;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.security.ActiveOrganizationResolver;
import com.pawcare.security.CustomUserDetails;
import com.pawcare.security.OrganizationContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.List;
import java.util.Optional;
import java.util.Set;

@ControllerAdvice
public class WorkspaceHeaderAdvice {

    private final ActiveOrganizationResolver activeOrganizationResolver;
    private final OrganizationMemberService organizationMemberService;
    private final PermissionCheckService permissionCheckService;
    private final OrgJoinRequestRepository orgJoinRequestRepository;

    public WorkspaceHeaderAdvice(
            ActiveOrganizationResolver activeOrganizationResolver,
            OrganizationMemberService organizationMemberService,
            PermissionCheckService permissionCheckService,
            OrgJoinRequestRepository orgJoinRequestRepository
    ) {
        this.activeOrganizationResolver = activeOrganizationResolver;
        this.organizationMemberService = organizationMemberService;
        this.permissionCheckService = permissionCheckService;
        this.orgJoinRequestRepository = orgJoinRequestRepository;
    }

    @ModelAttribute
    public void populateWorkspaceAttributes(
            Authentication authentication,
            HttpServletRequest request,
            Model model
    ) {
        if (authentication == null || !(authentication.getPrincipal() instanceof CustomUserDetails details)) {
            return;
        }
        String uri = request.getRequestURI();
        if (uri != null && uri.startsWith("/admin")) {
            return;
        }

        HttpSession session = request.getSession(true);
        Optional<OrganizationContext> activeOpt = activeOrganizationResolver.resolve(details.getUserId(), session);
        List<UserOrganizationMembershipDto> myWorkspaces =
                organizationMemberService.listActiveUserOrganizations(details.getUserId());

        OrganizationContext activeWorkspace = activeOpt.orElse(null);
        String dashboardUrl = (activeWorkspace != null && activeWorkspace.isPetShop())
                ? "/shop/dashboard"
                : "/dashboard";

        Set<String> currentPermissions = (activeWorkspace != null)
                ? permissionCheckService.getCurrentPermissions(details.getUserId(), activeWorkspace.organizationId())
                : Set.of();
        List<String> currentMemberRoles = (activeWorkspace != null)
                ? permissionCheckService.getMemberRoles(details.getUserId(), activeWorkspace.organizationId())
                : List.of();

        long pendingJoinRequestCount = (activeWorkspace != null
                && currentPermissions.contains(PermissionMatrix.MEMBER_MANAGE))
                ? orgJoinRequestRepository.countByOrganizationIdAndStatus(
                        activeWorkspace.organizationId(), JoinRequestStatus.PENDING)
                : 0L;

        model.addAttribute("activeWorkspace", activeWorkspace);
        model.addAttribute("myWorkspaces", myWorkspaces);
        model.addAttribute("activeWorkspaceDashboardUrl", dashboardUrl);
        model.addAttribute("currentPermissions", currentPermissions);
        model.addAttribute("currentMemberRoles", currentMemberRoles);
        model.addAttribute("pendingJoinRequestCount", pendingJoinRequestCount);
    }
}
