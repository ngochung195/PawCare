package com.pawcare.organization.controller;

import com.pawcare.customer.dto.CustomerSummaryDto;
import com.pawcare.customer.entity.CustomerStatus;
import com.pawcare.customer.repository.CustomerRepository;
import com.pawcare.customer.service.CustomerService;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.InviteCodeStatus;
import com.pawcare.organization.entity.JoinRequestStatus;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.repository.OrgInviteCodeRepository;
import com.pawcare.organization.repository.OrgJoinRequestRepository;
import com.pawcare.organization.service.OrganizationMemberService;
import com.pawcare.organization.service.OrganizationService;
import com.pawcare.pet.repository.PetRepository;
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

import java.util.List;
import java.util.Optional;

@Controller
@RequestMapping("/shop")
public class ShopDashboardController {

    public record SpeciesStatItem(String label, long count, int percentage) {
    }

    private final ActiveOrganizationResolver activeOrganizationResolver;
    private final OrganizationAccessGuard organizationAccessGuard;
    private final OrganizationService organizationService;
    private final OrganizationMemberService organizationMemberService;
    private final CustomerService customerService;
    private final CustomerRepository customerRepository;
    private final PetRepository petRepository;
    private final OrgJoinRequestRepository joinRequestRepository;
    private final OrgInviteCodeRepository inviteCodeRepository;

    public ShopDashboardController(
            ActiveOrganizationResolver activeOrganizationResolver,
            OrganizationAccessGuard organizationAccessGuard,
            OrganizationService organizationService,
            OrganizationMemberService organizationMemberService,
            CustomerService customerService,
            CustomerRepository customerRepository,
            PetRepository petRepository,
            OrgJoinRequestRepository joinRequestRepository,
            OrgInviteCodeRepository inviteCodeRepository
    ) {
        this.activeOrganizationResolver = activeOrganizationResolver;
        this.organizationAccessGuard = organizationAccessGuard;
        this.organizationService = organizationService;
        this.organizationMemberService = organizationMemberService;
        this.customerService = customerService;
        this.customerRepository = customerRepository;
        this.petRepository = petRepository;
        this.joinRequestRepository = joinRequestRepository;
        this.inviteCodeRepository = inviteCodeRepository;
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
        Long orgId = verified.organizationId();
        OrganizationSummaryDto shop = organizationService.getById(orgId);

        boolean canViewCustomers = organizationAccessGuard.hasPermission(
                currentUser.getUserId(), orgId, PermissionMatrix.CUSTOMER_VIEW
        );
        boolean canManageCustomers = organizationAccessGuard.hasPermission(
                currentUser.getUserId(), orgId, PermissionMatrix.CUSTOMER_MANAGE
        );
        boolean canManageMembers = organizationAccessGuard.hasPermission(
                currentUser.getUserId(), orgId, PermissionMatrix.MEMBER_MANAGE
        );

        long activeCustomerCount = customerRepository.countByOrganizationIdAndStatus(orgId, CustomerStatus.ACTIVE);
        long inactiveCustomerCount = customerRepository.countByOrganizationIdAndStatus(orgId, CustomerStatus.INACTIVE);
        long totalCustomerCount = activeCustomerCount + inactiveCustomerCount;

        long totalShopPetCount = petRepository.countByOrganizationIdAndCustomerIsNotNull(orgId);
        List<SpeciesStatItem> speciesBreakdown = petRepository.countShopPetsGroupedBySpecies(orgId)
                .stream()
                .map(row -> {
                    int pct = totalShopPetCount > 0
                            ? (int) Math.round((row.getPetCount() * 100.0) / totalShopPetCount)
                            : 0;
                    return new SpeciesStatItem(row.getSpecies().getDisplayName(), row.getPetCount(), pct);
                })
                .toList();

        long activeMemberCount = organizationMemberService.listActiveMembers(orgId).size();
        long pendingJoinCount = canManageMembers
                ? joinRequestRepository.countByOrganizationIdAndStatus(orgId, JoinRequestStatus.PENDING)
                : 0L;
        long activeInviteCodeCount = canManageMembers
                ? inviteCodeRepository.countByOrganizationIdAndStatus(orgId, InviteCodeStatus.ACTIVE)
                : 0L;

        List<CustomerSummaryDto> recentCustomers = canViewCustomers
                ? customerService.searchCustomers(currentUser.getUserId(), orgId, null, null)
                        .stream().limit(5).toList()
                : List.of();

        model.addAttribute("pageTitle", shop.name() + " – Pet Shop Dashboard – PawCare");
        model.addAttribute("shop", shop);
        model.addAttribute("workspace", verified);
        model.addAttribute("canViewCustomers", canViewCustomers);
        model.addAttribute("canManageCustomers", canManageCustomers);
        model.addAttribute("canManageMembers", canManageMembers);
        model.addAttribute("activeCustomerCount", activeCustomerCount);
        model.addAttribute("totalCustomerCount", totalCustomerCount);
        model.addAttribute("totalShopPetCount", totalShopPetCount);
        model.addAttribute("speciesBreakdown", speciesBreakdown);
        model.addAttribute("activeMemberCount", activeMemberCount);
        model.addAttribute("pendingJoinCount", pendingJoinCount);
        model.addAttribute("activeInviteCodeCount", activeInviteCodeCount);
        model.addAttribute("recentCustomers", recentCustomers);
        return "shop/dashboard";
    }
}
