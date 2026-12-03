package com.pawcare.household.controller;

import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.household.dto.HouseholdDetailDto;
import com.pawcare.household.dto.HouseholdForm;
import com.pawcare.household.dto.HouseholdSummaryDto;
import com.pawcare.household.dto.InviteMemberForm;
import com.pawcare.household.service.HouseholdService;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.security.ActiveHouseholdResolver;
import com.pawcare.security.CustomUserDetails;
import com.pawcare.security.HouseholdAccessGuard;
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

import java.util.List;

@Controller
@RequestMapping("/households")
public class HouseholdController {

    private final HouseholdService householdService;
    private final ActiveHouseholdResolver activeHouseholdResolver;
    private final HouseholdAccessGuard householdAccessGuard;

    public HouseholdController(
            HouseholdService householdService,
            ActiveHouseholdResolver activeHouseholdResolver,
            HouseholdAccessGuard householdAccessGuard
    ) {
        this.householdService = householdService;
        this.activeHouseholdResolver = activeHouseholdResolver;
        this.householdAccessGuard = householdAccessGuard;
    }

    @GetMapping
    public String listHouseholds(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            Model model
    ) {
        List<HouseholdSummaryDto> households = householdService.listMyHouseholds(currentUser.getUserId());
        Long activeId = activeHouseholdResolver.resolveActiveHouseholdId(currentUser.getUserId(), session).orElse(null);

        model.addAttribute("pageTitle", "Hộ gia đình của tôi – PawCare");
        model.addAttribute("households", households);
        model.addAttribute("activeHouseholdId", activeId);
        return "household/list";
    }

    @GetMapping("/new")
    public String showCreateForm(Model model) {
        model.addAttribute("pageTitle", "Tạo hộ gia đình mới – PawCare");
        model.addAttribute("householdForm", new HouseholdForm());
        model.addAttribute("isEdit", false);
        return "household/form";
    }

    @PostMapping
    public String createHousehold(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @Valid @ModelAttribute("householdForm") HouseholdForm form,
            BindingResult bindingResult,
            HttpSession session,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("pageTitle", "Tạo hộ gia đình mới – PawCare");
            model.addAttribute("isEdit", false);
            return "household/form";
        }

        HouseholdSummaryDto created = householdService.createHousehold(currentUser.getUserId(), form);
        activeHouseholdResolver.setActiveHouseholdId(currentUser.getUserId(), created.id(), session);
        redirectAttributes.addFlashAttribute("successMessage", "Tạo hộ gia đình thành công.");
        return "redirect:/households/" + created.id();
    }

    @GetMapping("/{id}")
    public String viewDetail(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            Model model
    ) {
        HouseholdDetailDto detail = householdService.getHouseholdDetail(currentUser.getUserId(), id);
        Long activeId = activeHouseholdResolver.resolveActiveHouseholdId(currentUser.getUserId(), session).orElse(null);

        boolean canManageOrg = householdAccessGuard.hasPermissionAllowLocked(
                currentUser.getUserId(), id, PermissionMatrix.ORG_MANAGE
        );
        boolean canManageMembers = householdAccessGuard.hasPermissionAllowLocked(
                currentUser.getUserId(), id, PermissionMatrix.MEMBER_MANAGE
        );

        model.addAttribute("pageTitle", detail.name() + " – PawCare");
        model.addAttribute("household", detail);
        model.addAttribute("activeHouseholdId", activeId);
        model.addAttribute("canManageOrg", canManageOrg);
        model.addAttribute("canManageMembers", canManageMembers);
        if (!model.containsAttribute("inviteForm")) {
            model.addAttribute("inviteForm", new InviteMemberForm());
        }
        return "household/detail";
    }

    @GetMapping("/{id}/edit")
    public String showEditForm(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        HouseholdDetailDto detail = householdService.getHouseholdDetail(currentUser.getUserId(), id);
        if (!householdAccessGuard.hasPermissionAllowLocked(currentUser.getUserId(), id, PermissionMatrix.ORG_MANAGE)) {
            throw new AccessDeniedHouseholdException("Chỉ Chủ hộ mới có quyền chỉnh sửa thông tin hộ gia đình.");
        }
        if (detail.isLocked()) {
            redirectAttributes.addFlashAttribute("warningMessage", "Hộ gia đình đang bị khóa. Hãy mở khóa trước khi chỉnh sửa.");
            return "redirect:/households/" + id;
        }
        model.addAttribute("pageTitle", "Chỉnh sửa hộ gia đình – PawCare");
        model.addAttribute("householdForm", detail.toForm());
        model.addAttribute("householdId", id);
        model.addAttribute("isEdit", true);
        return "household/form";
    }

    @PostMapping("/{id}/edit")
    public String updateHousehold(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @Valid @ModelAttribute("householdForm") HouseholdForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("pageTitle", "Chỉnh sửa hộ gia đình – PawCare");
            model.addAttribute("householdId", id);
            model.addAttribute("isEdit", true);
            return "household/form";
        }

        householdService.updateHousehold(currentUser.getUserId(), id, form);
        redirectAttributes.addFlashAttribute("successMessage", "Cập nhật thông tin hộ gia đình thành công.");
        return "redirect:/households/" + id;
    }

    @PostMapping("/{id}/switch")
    public String switchActiveHousehold(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        HouseholdDetailDto detail = householdService.getHouseholdDetail(currentUser.getUserId(), id);
        if (detail.isLocked()) {
            redirectAttributes.addFlashAttribute("warningMessage", "Không thể chọn hộ gia đình đang bị khóa làm không gian làm việc.");
            return "redirect:/households";
        }
        activeHouseholdResolver.setActiveHouseholdId(currentUser.getUserId(), id, session);
        redirectAttributes.addFlashAttribute("successMessage", "Đã chuyển hộ gia đình đang làm việc.");
        return "redirect:/households/" + id;
    }

    @PostMapping("/{id}/members/{memberId}/transfer-ownership")
    public String transferOwnership(
            @PathVariable Long id,
            @PathVariable Long memberId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            householdService.transferOwnership(currentUser.getUserId(), id, memberId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã chuyển quyền Chủ hộ thành công.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/households/" + id;
    }

    @PostMapping("/{id}/members/{memberId}/remove")
    public String removeMember(
            @PathVariable Long id,
            @PathVariable Long memberId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            householdService.removeMember(currentUser.getUserId(), id, memberId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa thành viên khỏi hộ gia đình.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/households/" + id;
    }

    @PostMapping("/{id}/leave")
    public String leaveHousehold(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        try {
            householdService.leaveHousehold(currentUser.getUserId(), id);
            activeHouseholdResolver.clearIfMatches(id, session);
            redirectAttributes.addFlashAttribute("successMessage", "Bạn đã rời khỏi hộ gia đình.");
            return "redirect:/households";
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/households/" + id;
        }
    }

    @PostMapping("/{id}/lock")
    public String lockHousehold(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        householdService.lockHousehold(currentUser.getUserId(), id);
        activeHouseholdResolver.clearIfMatches(id, session);
        redirectAttributes.addFlashAttribute("successMessage", "Đã khóa hộ gia đình thành công.");
        return "redirect:/households/" + id;
    }

    @PostMapping("/{id}/unlock")
    public String unlockHousehold(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        try {
            householdService.unlockHousehold(currentUser.getUserId(), id);
            activeHouseholdResolver.setActiveHouseholdId(currentUser.getUserId(), id, session);
            redirectAttributes.addFlashAttribute("successMessage", "Đã mở khóa hộ gia đình thành công.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/households/" + id;
    }

    @PostMapping("/{id}/delete")
    public String deleteHousehold(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        householdService.deleteHousehold(currentUser.getUserId(), id);
        activeHouseholdResolver.clearIfMatches(id, session);
        redirectAttributes.addFlashAttribute("successMessage", "Đã xóa hộ gia đình khỏi danh sách.");
        return "redirect:/households";
    }
}
