package com.pawcare.customer.controller;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.storage.LocalFileStorageService;
import com.pawcare.customer.dto.CustomerDeactivationRequestDto;
import com.pawcare.customer.dto.CustomerDetailDto;
import com.pawcare.customer.dto.CustomerForm;
import com.pawcare.customer.dto.CustomerPetForm;
import com.pawcare.customer.dto.CustomerSummaryDto;
import com.pawcare.customer.entity.CustomerStatus;
import com.pawcare.customer.service.CustomerService;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.pet.entity.PetGender;
import com.pawcare.pet.entity.PetSpecies;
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
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Optional;

@Controller
@RequestMapping("/shop/customers")
public class CustomerController {

    private final CustomerService customerService;
    private final ActiveOrganizationResolver activeOrganizationResolver;
    private final OrganizationAccessGuard organizationAccessGuard;
    private final LocalFileStorageService fileStorageService;

    public CustomerController(
            CustomerService customerService,
            ActiveOrganizationResolver activeOrganizationResolver,
            OrganizationAccessGuard organizationAccessGuard,
            LocalFileStorageService fileStorageService
    ) {
        this.customerService = customerService;
        this.activeOrganizationResolver = activeOrganizationResolver;
        this.organizationAccessGuard = organizationAccessGuard;
        this.fileStorageService = fileStorageService;
    }

    @GetMapping
    public String listCustomers(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "status", required = false) CustomerStatus status,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.CUSTOMER_VIEW
        );

        List<CustomerSummaryDto> customers = customerService.searchCustomers(
                currentUser.getUserId(), shop.organizationId(), status, keyword
        );
        boolean canManageCustomer = organizationAccessGuard.hasPermission(
                currentUser.getUserId(), shop.organizationId(), PermissionMatrix.CUSTOMER_MANAGE
        );
        boolean canApproveCustomerDelete = organizationAccessGuard.hasPermission(
                currentUser.getUserId(), shop.organizationId(), PermissionMatrix.EMPLOYEE_MANAGE
        );
        List<CustomerDeactivationRequestDto> pendingDeactivationRequests = canApproveCustomerDelete
                ? customerService.listPendingDeactivationRequests(currentUser.getUserId(), shop.organizationId())
                : List.of();
        java.util.Set<Long> pendingDeleteCustomerIds = customerService.findPendingDeactivationCustomerIds(shop.organizationId());

        model.addAttribute("pageTitle", "Khách hàng – " + shop.organizationName() + " – PawCare");
        model.addAttribute("workspace", shop);
        model.addAttribute("customers", customers);
        model.addAttribute("keyword", keyword == null ? "" : keyword.trim());
        model.addAttribute("selectedStatus", status);
        model.addAttribute("statuses", CustomerStatus.values());
        model.addAttribute("canManageCustomer", canManageCustomer);
        model.addAttribute("canApproveCustomerDelete", canApproveCustomerDelete);
        model.addAttribute("pendingDeactivationRequests", pendingDeactivationRequests);
        model.addAttribute("pendingDeleteCustomerIds", pendingDeleteCustomerIds);
        return "customer/list";
    }

    @GetMapping("/new")
    public String showCreateForm(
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
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.CUSTOMER_MANAGE
        );

        if (!model.containsAttribute("customerForm")) {
            model.addAttribute("customerForm", new CustomerForm());
        }
        model.addAttribute("pageTitle", "Thêm khách hàng mới – " + shop.organizationName() + " – PawCare");
        model.addAttribute("workspace", shop);
        model.addAttribute("isEdit", false);
        return "customer/form";
    }

    @PostMapping
    public String createCustomer(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @Valid @ModelAttribute("customerForm") CustomerForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.CUSTOMER_MANAGE
        );

        if (bindingResult.hasErrors()) {
            model.addAttribute("pageTitle", "Thêm khách hàng mới – " + shop.organizationName() + " – PawCare");
            model.addAttribute("workspace", shop);
            model.addAttribute("isEdit", false);
            return "customer/form";
        }

        try {
            CustomerDetailDto created = customerService.createCustomer(currentUser.getUserId(), shop.organizationId(), form);
            redirectAttributes.addFlashAttribute("successMessage", "Đã thêm hồ sơ khách hàng " + created.fullName() + ".");
            return "redirect:/shop/customers/" + created.id();
        } catch (BusinessRuleException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            model.addAttribute("pageTitle", "Thêm khách hàng mới – " + shop.organizationName() + " – PawCare");
            model.addAttribute("workspace", shop);
            model.addAttribute("isEdit", false);
            return "customer/form";
        }
    }

    @GetMapping("/{id}")
    public String viewCustomerDetail(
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
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.CUSTOMER_VIEW
        );

        CustomerDetailDto customer = customerService.getCustomerDetail(currentUser.getUserId(), shop.organizationId(), id);
        boolean canManageCustomer = organizationAccessGuard.hasPermission(
                currentUser.getUserId(), shop.organizationId(), PermissionMatrix.CUSTOMER_MANAGE
        );
        boolean canApproveCustomerDelete = organizationAccessGuard.hasPermission(
                currentUser.getUserId(), shop.organizationId(), PermissionMatrix.EMPLOYEE_MANAGE
        );
        boolean canManagePet = organizationAccessGuard.hasPermission(
                currentUser.getUserId(), shop.organizationId(), PermissionMatrix.PET_MANAGE
        );
        CustomerDeactivationRequestDto pendingDeactivationRequest =
                customerService.findPendingDeactivationRequest(shop.organizationId(), customer.id());

        if (!model.containsAttribute("petForm")) {
            model.addAttribute("petForm", new CustomerPetForm());
        }
        model.addAttribute("pageTitle", customer.fullName() + " – Khách hàng – PawCare");
        model.addAttribute("workspace", shop);
        model.addAttribute("customer", customer);
        model.addAttribute("canManageCustomer", canManageCustomer);
        model.addAttribute("canApproveCustomerDelete", canApproveCustomerDelete);
        model.addAttribute("pendingDeactivationRequest", pendingDeactivationRequest);
        model.addAttribute("canManagePet", canManagePet);
        model.addAttribute("petSpeciesList", PetSpecies.values());
        model.addAttribute("petGenderList", PetGender.values());
        return "customer/detail";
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
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.CUSTOMER_MANAGE
        );

        CustomerDetailDto customer = customerService.getCustomerDetail(currentUser.getUserId(), shop.organizationId(), id);
        model.addAttribute("pageTitle", "Chỉnh sửa khách hàng – " + customer.fullName() + " – PawCare");
        model.addAttribute("workspace", shop);
        model.addAttribute("customerForm", customer.toForm());
        model.addAttribute("customerId", customer.id());
        model.addAttribute("isEdit", true);
        return "customer/form";
    }

    @PostMapping("/{id}/edit")
    public String updateCustomer(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @Valid @ModelAttribute("customerForm") CustomerForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.CUSTOMER_MANAGE
        );

        if (bindingResult.hasErrors()) {
            model.addAttribute("pageTitle", "Chỉnh sửa khách hàng – PawCare");
            model.addAttribute("workspace", shop);
            model.addAttribute("customerId", id);
            model.addAttribute("isEdit", true);
            return "customer/form";
        }

        try {
            customerService.updateCustomer(currentUser.getUserId(), shop.organizationId(), id, form);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật thông tin khách hàng.");
            return "redirect:/shop/customers/" + id;
        } catch (BusinessRuleException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            model.addAttribute("pageTitle", "Chỉnh sửa khách hàng – PawCare");
            model.addAttribute("workspace", shop);
            model.addAttribute("customerId", id);
            model.addAttribute("isEdit", true);
            return "customer/form";
        }
    }

    @PostMapping("/{id}/deactivate")
    public String deactivateCustomer(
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
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );

        try {
            customerService.deactivateCustomer(currentUser.getUserId(), shop.organizationId(), id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã vô hiệu hóa hồ sơ khách hàng.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/customers/" + id;
    }

    @PostMapping("/{id}/reactivate")
    public String reactivateCustomer(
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
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );

        try {
            customerService.reactivateCustomer(currentUser.getUserId(), shop.organizationId(), id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã kích hoạt lại hồ sơ khách hàng.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/customers/" + id;
    }

    @PostMapping("/{id}/delete")
    public String deleteCustomer(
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
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );

        try {
            customerService.deleteCustomer(currentUser.getUserId(), shop.organizationId(), id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa hồ sơ khách hàng.");
            return "redirect:/shop/customers";
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/shop/customers/" + id;
        }
    }

    @PostMapping("/{id}/request-deactivate")
    public String requestDeactivateCustomer(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "reason", required = false) String reason,
            @RequestParam(name = "returnTo", required = false) String returnTo,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.CUSTOMER_MANAGE
        );

        try {
            customerService.requestCustomerDeactivation(currentUser.getUserId(), shop.organizationId(), id, reason);
            redirectAttributes.addFlashAttribute("successMessage", "Đã gửi đơn yêu cầu xóa khách hàng tới Quản lý / Chủ cửa hàng.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "list".equalsIgnoreCase(returnTo) ? "redirect:/shop/customers" : "redirect:/shop/customers/" + id;
    }

    @PostMapping("/deactivation-requests/{requestId}/approve")
    public String approveDeactivationRequest(
            @PathVariable Long requestId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "returnCustomerId", required = false) Long returnCustomerId,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );

        try {
            boolean deleted = customerService.approveDeactivationRequest(currentUser.getUserId(), shop.organizationId(), requestId);
            if (deleted) {
                redirectAttributes.addFlashAttribute("successMessage", "Đã duyệt đơn và xóa hồ sơ khách hàng.");
                return "redirect:/shop/customers";
            }
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Đã duyệt đơn. Do khách hàng có thú cưng liên kết, hồ sơ đã chuyển sang Ngừng hoạt động để bảo toàn dữ liệu."
            );
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return returnCustomerId != null ? "redirect:/shop/customers/" + returnCustomerId : "redirect:/shop/customers";
    }

    @PostMapping("/deactivation-requests/{requestId}/reject")
    public String rejectDeactivationRequest(
            @PathVariable Long requestId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "returnCustomerId", required = false) Long returnCustomerId,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );

        try {
            customerService.rejectDeactivationRequest(currentUser.getUserId(), shop.organizationId(), requestId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã từ chối yêu cầu vô hiệu hóa khách hàng.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return returnCustomerId != null ? "redirect:/shop/customers/" + returnCustomerId : "redirect:/shop/customers";
    }

    @PostMapping("/{id}/pets")
    public String addPetForCustomer(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @Valid @ModelAttribute("petForm") CustomerPetForm petForm,
            BindingResult bindingResult,
            @RequestParam(name = "avatarFile", required = false) MultipartFile avatarFile,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.PET_MANAGE
        );

        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Vui lòng kiểm tra lại thông tin thú cưng.");
            return "redirect:/shop/customers/" + id;
        }

        try {
            String avatarUrl = storePetAvatarIfPresent(avatarFile);
            customerService.addPetForCustomer(currentUser.getUserId(), shop.organizationId(), id, petForm, avatarUrl);
            redirectAttributes.addFlashAttribute("successMessage", "Đã thêm thú cưng cho khách hàng.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/customers/" + id;
    }

    @PostMapping("/{id}/pets/{petId}/edit")
    public String updateCustomerPet(
            @PathVariable Long id,
            @PathVariable Long petId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @Valid @ModelAttribute CustomerPetForm petForm,
            BindingResult bindingResult,
            @RequestParam(name = "avatarFile", required = false) MultipartFile avatarFile,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.PET_MANAGE
        );

        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Vui lòng kiểm tra lại thông tin thú cưng cần cập nhật.");
            return "redirect:/shop/customers/" + id;
        }

        try {
            String avatarUrl = storePetAvatarIfPresent(avatarFile);
            customerService.updateCustomerPet(currentUser.getUserId(), shop.organizationId(), id, petId, petForm, avatarUrl);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật thông tin thú cưng.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/customers/" + id;
    }

    @PostMapping("/{id}/pets/{petId}/archive")
    public String archiveCustomerPet(
            @PathVariable Long id,
            @PathVariable Long petId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.PET_MANAGE
        );

        try {
            customerService.archiveCustomerPet(currentUser.getUserId(), shop.organizationId(), id, petId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã lưu trữ hồ sơ thú cưng.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/customers/" + id;
    }

    @PostMapping("/{id}/pets/{petId}/restore")
    public String restoreCustomerPet(
            @PathVariable Long id,
            @PathVariable Long petId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.PET_MANAGE
        );

        try {
            customerService.restoreCustomerPet(currentUser.getUserId(), shop.organizationId(), id, petId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã khôi phục hồ sơ thú cưng.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/customers/" + id;
    }

    private String storePetAvatarIfPresent(MultipartFile avatarFile) {
        if (avatarFile != null && !avatarFile.isEmpty()) {
            return fileStorageService.storeImage(avatarFile, "pets");
        }
        return null;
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
                    "Chức năng Quản lý khách hàng chỉ khả dụng khi bạn đang làm việc tại một Pet Shop."
            );
            return Optional.empty();
        }
        return ctxOpt;
    }
}
