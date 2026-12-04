package com.pawcare.household.controller;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.household.dto.HouseholdDetailDto;
import com.pawcare.household.dto.InviteMemberForm;
import com.pawcare.household.service.HouseholdService;
import com.pawcare.household.service.InvitationService;
import com.pawcare.organization.dto.SubmitJoinRequestForm;
import com.pawcare.organization.service.OrgJoinRequestService;
import com.pawcare.organization.service.OrganizationOwnershipService;
import com.pawcare.security.ActiveHouseholdResolver;
import com.pawcare.security.CustomUserDetails;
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

@Controller
public class InvitationController {

    private final InvitationService invitationService;
    private final HouseholdService householdService;
    private final ActiveHouseholdResolver activeHouseholdResolver;
    private final OrgJoinRequestService orgJoinRequestService;
    private final OrganizationOwnershipService ownershipService;

    public InvitationController(
            InvitationService invitationService,
            HouseholdService householdService,
            ActiveHouseholdResolver activeHouseholdResolver,
            OrgJoinRequestService orgJoinRequestService,
            OrganizationOwnershipService ownershipService
    ) {
        this.invitationService = invitationService;
        this.householdService = householdService;
        this.activeHouseholdResolver = activeHouseholdResolver;
        this.orgJoinRequestService = orgJoinRequestService;
        this.ownershipService = ownershipService;
    }

    @GetMapping("/invitations")
    public String listMyInvitations(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @RequestParam(name = "code", required = false) String prefillCode,
            Model model
    ) {
        if (!model.containsAttribute("joinForm")) {
            SubmitJoinRequestForm form = new SubmitJoinRequestForm();
            if (prefillCode != null && !prefillCode.isBlank()) {
                form.setCode(prefillCode.trim().toUpperCase());
            }
            model.addAttribute("joinForm", form);
        }
        model.addAttribute("pageTitle", "Lời mời & Tham gia bằng mã mời – PawCare");
        model.addAttribute("invitations", invitationService.listMyPendingInvitations(currentUser.getEmail()));
        model.addAttribute("myJoinRequests", orgJoinRequestService.listMyJoinRequests(currentUser.getUserId()));
        model.addAttribute("pendingOwnershipTransfers", ownershipService.listPendingTransfersForRecipient(currentUser.getUserId()));
        return "household/invitations";
    }

    @PostMapping("/households/{householdId}/invitations")
    public String sendInvitation(
            @PathVariable Long householdId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @Valid @ModelAttribute("inviteForm") InviteMemberForm inviteForm,
            BindingResult bindingResult,
            HttpSession session,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        if (bindingResult.hasErrors()) {
            HouseholdDetailDto detail = householdService.getHouseholdDetail(currentUser.getUserId(), householdId);
            Long activeId = activeHouseholdResolver.resolveActiveHouseholdId(currentUser.getUserId(), session).orElse(null);
            model.addAttribute("pageTitle", detail.name() + " – PawCare");
            model.addAttribute("household", detail);
            model.addAttribute("activeHouseholdId", activeId);
            return "household/detail";
        }

        try {
            invitationService.sendInvitation(currentUser.getUserId(), householdId, inviteForm);
            redirectAttributes.addFlashAttribute("successMessage", "Đã gửi lời mời tham gia hộ gia đình.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/households/" + householdId;
    }

    @PostMapping("/households/{householdId}/invitations/{invitationId}/cancel")
    public String cancelInvitation(
            @PathVariable Long householdId,
            @PathVariable Long invitationId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            invitationService.cancelInvitation(currentUser.getUserId(), householdId, invitationId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã hủy lời mời.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/households/" + householdId;
    }

    @PostMapping("/invitations/{invitationId}/accept")
    public String acceptInvitation(
            @PathVariable Long invitationId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        try {
            Long joinedHouseholdId = invitationService.acceptInvitation(
                    currentUser.getUserId(),
                    currentUser.getEmail(),
                    invitationId
            );
            activeHouseholdResolver.setActiveHouseholdId(currentUser.getUserId(), joinedHouseholdId, session);
            redirectAttributes.addFlashAttribute("successMessage", "Bạn đã tham gia hộ gia đình thành công.");
            return "redirect:/households/" + joinedHouseholdId;
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/invitations";
        }
    }

    @PostMapping("/invitations/{invitationId}/decline")
    public String declineInvitation(
            @PathVariable Long invitationId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            invitationService.declineInvitation(currentUser.getEmail(), invitationId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã từ chối lời mời.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/invitations";
    }
}
