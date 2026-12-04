package com.pawcare.appointment.controller;

import com.pawcare.appointment.dto.AppointmentDetailDto;
import com.pawcare.appointment.dto.AppointmentForm;
import com.pawcare.appointment.dto.AppointmentStaffDto;
import com.pawcare.appointment.dto.AppointmentSummaryDto;
import com.pawcare.appointment.dto.EmployeeAvailabilityDto;
import com.pawcare.appointment.entity.AppointmentStatus;
import com.pawcare.appointment.entity.StaffAssignmentRole;
import com.pawcare.appointment.service.AppointmentService;
import com.pawcare.appointment.service.AppointmentStaffService;
import com.pawcare.catalog.dto.CatalogItemDto;
import com.pawcare.catalog.entity.CatalogItemStatus;
import com.pawcare.catalog.service.CareTaskCatalogService;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.customer.dto.CustomerSummaryDto;
import com.pawcare.customer.entity.CustomerStatus;
import com.pawcare.customer.service.CustomerService;
import com.pawcare.execution.service.CarePhotoService;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.security.ActiveOrganizationResolver;
import com.pawcare.security.CustomUserDetails;
import com.pawcare.security.OrganizationAccessGuard;
import com.pawcare.security.OrganizationContext;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

@Controller
@RequestMapping("/shop/appointments")
public class AppointmentController {

    public record PetOption(Long id, Long customerId, String label) {
    }

    private final AppointmentService appointmentService;
    private final AppointmentStaffService appointmentStaffService;
    private final CarePhotoService carePhotoService;
    private final CustomerService customerService;
    private final CareTaskCatalogService catalogService;
    private final PetRepository petRepository;
    private final ActiveOrganizationResolver activeOrganizationResolver;
    private final OrganizationAccessGuard organizationAccessGuard;

    public AppointmentController(
            AppointmentService appointmentService,
            AppointmentStaffService appointmentStaffService,
            CarePhotoService carePhotoService,
            CustomerService customerService,
            CareTaskCatalogService catalogService,
            PetRepository petRepository,
            ActiveOrganizationResolver activeOrganizationResolver,
            OrganizationAccessGuard organizationAccessGuard
    ) {
        this.appointmentService = appointmentService;
        this.appointmentStaffService = appointmentStaffService;
        this.carePhotoService = carePhotoService;
        this.customerService = customerService;
        this.catalogService = catalogService;
        this.petRepository = petRepository;
        this.activeOrganizationResolver = activeOrganizationResolver;
        this.organizationAccessGuard = organizationAccessGuard;
    }

    @GetMapping
    public String listAppointments(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(name = "status", required = false) AppointmentStatus status,
            @RequestParam(name = "keyword", required = false) String keyword,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = shopOpt.get();

        List<AppointmentSummaryDto> appointments = appointmentService.searchAppointments(
                currentUser.getUserId(), shop.organizationId(), date, status, keyword
        );
        boolean canManageAppointment = organizationAccessGuard.hasPermission(
                currentUser.getUserId(), shop.organizationId(), PermissionMatrix.APPOINTMENT_MANAGE
        );

        model.addAttribute("pageTitle", "Lịch hẹn – " + shop.organizationName() + " – PawCare");
        model.addAttribute("workspace", shop);
        model.addAttribute("appointments", appointments);
        model.addAttribute("selectedDate", date);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("keyword", keyword == null ? "" : keyword.trim());
        model.addAttribute("statuses", AppointmentStatus.values());
        model.addAttribute("canManageAppointment", canManageAppointment);
        return "appointment/list";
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
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.APPOINTMENT_MANAGE
        );

        if (!model.containsAttribute("appointmentForm")) {
            AppointmentForm defaultForm = new AppointmentForm();
            defaultForm.setStartAt(LocalDateTime.of(LocalDate.now(), LocalTime.of(9, 0)));
            model.addAttribute("appointmentForm", defaultForm);
        }
        populateFormOptions(currentUser.getUserId(), shop, model);
        model.addAttribute("pageTitle", "Đặt lịch hẹn mới – " + shop.organizationName() + " – PawCare");
        model.addAttribute("isEdit", false);
        return "appointment/form";
    }

    @PostMapping
    public String createAppointment(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @Valid @ModelAttribute("appointmentForm") AppointmentForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.APPOINTMENT_MANAGE
        );

        if (bindingResult.hasErrors()) {
            populateFormOptions(currentUser.getUserId(), shop, model);
            model.addAttribute("pageTitle", "Đặt lịch hẹn mới – PawCare");
            model.addAttribute("isEdit", false);
            return "appointment/form";
        }

        try {
            AppointmentDetailDto created = appointmentService.createAppointment(currentUser.getUserId(), shop.organizationId(), form);
            redirectAttributes.addFlashAttribute("successMessage", "Đã tạo lịch hẹn #" + created.id() + " thành công.");
            return "redirect:/shop/appointments/" + created.id();
        } catch (BusinessRuleException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            populateFormOptions(currentUser.getUserId(), shop, model);
            model.addAttribute("pageTitle", "Đặt lịch hẹn mới – PawCare");
            model.addAttribute("isEdit", false);
            return "appointment/form";
        }
    }

    @GetMapping("/{id}")
    public String viewAppointmentDetail(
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
        OrganizationContext shop = shopOpt.get();

        AppointmentDetailDto appointment = appointmentService.getAppointmentDetail(
                currentUser.getUserId(), shop.organizationId(), id
        );
        boolean canManageAppointment = organizationAccessGuard.hasPermission(
                currentUser.getUserId(), shop.organizationId(), PermissionMatrix.APPOINTMENT_MANAGE
        );
        List<AppointmentStaffDto> staffAssignments = appointmentStaffService.listStaffAssignments(
                currentUser.getUserId(), shop.organizationId(), id
        );
        List<AppointmentStaffDto> activeStaffAssignments = staffAssignments.stream()
                .filter(AppointmentStaffDto::isActive)
                .toList();
        List<AppointmentStaffDto> historyStaffAssignments = staffAssignments.stream()
                .filter(a -> !a.isActive())
                .toList();
        List<EmployeeAvailabilityDto> staffAvailability = appointmentStaffService.evaluateStaffAvailability(
                currentUser.getUserId(), shop.organizationId(), appointment.startAt(), appointment.endAt(), appointment.id()
        );
        boolean canModifyStaff = canManageAppointment
                && AppointmentStaffService.BUSY_APPOINTMENT_STATUSES.contains(appointment.status());

        model.addAttribute("pageTitle", "Lịch hẹn #" + appointment.id() + " – PawCare");
        model.addAttribute("workspace", shop);
        model.addAttribute("appointment", appointment);
        model.addAttribute("canManageAppointment", canManageAppointment);
        model.addAttribute("canModifyStaff", canModifyStaff);
        model.addAttribute("activeStaffAssignments", activeStaffAssignments);
        model.addAttribute("historyStaffAssignments", historyStaffAssignments);
        model.addAttribute("staffAvailability", staffAvailability);
        model.addAttribute("staffRoles", StaffAssignmentRole.values());
        model.addAttribute("carePhotos", carePhotoService.listPhotosForAppointment(
                currentUser.getUserId(), shop.organizationId(), id
        ));
        return "appointment/detail";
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
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.APPOINTMENT_MANAGE
        );

        AppointmentDetailDto appointment = appointmentService.getAppointmentDetail(currentUser.getUserId(), shop.organizationId(), id);
        if (!appointment.isEditable()) {
            redirectAttributes.addFlashAttribute("warningMessage", "Lịch hẹn ở trạng thái " + appointment.status().getDisplayName() + " không thể chỉnh sửa.");
            return "redirect:/shop/appointments/" + id;
        }

        populateFormOptions(currentUser.getUserId(), shop, model);
        model.addAttribute("pageTitle", "Chỉnh sửa lịch hẹn #" + id + " – PawCare");
        model.addAttribute("appointmentForm", appointment.toForm());
        model.addAttribute("appointmentId", id);
        model.addAttribute("isEdit", true);
        return "appointment/form";
    }

    @PostMapping("/{id}/edit")
    public String updateAppointment(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @Valid @ModelAttribute("appointmentForm") AppointmentForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.APPOINTMENT_MANAGE
        );

        if (bindingResult.hasErrors()) {
            populateFormOptions(currentUser.getUserId(), shop, model);
            model.addAttribute("pageTitle", "Chỉnh sửa lịch hẹn #" + id + " – PawCare");
            model.addAttribute("appointmentId", id);
            model.addAttribute("isEdit", true);
            return "appointment/form";
        }

        try {
            appointmentService.updateAppointment(currentUser.getUserId(), shop.organizationId(), id, form);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật lịch hẹn #" + id + ".");
            return "redirect:/shop/appointments/" + id;
        } catch (BusinessRuleException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            populateFormOptions(currentUser.getUserId(), shop, model);
            model.addAttribute("pageTitle", "Chỉnh sửa lịch hẹn #" + id + " – PawCare");
            model.addAttribute("appointmentId", id);
            model.addAttribute("isEdit", true);
            return "appointment/form";
        }
    }

    @PostMapping("/{id}/status")
    public String changeStatus(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam("status") AppointmentStatus status,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.APPOINTMENT_MANAGE
        );

        try {
            appointmentService.changeStatus(currentUser.getUserId(), shop.organizationId(), id, status);
            redirectAttributes.addFlashAttribute("successMessage", "Đã chuyển trạng thái lịch hẹn sang " + status.getDisplayName() + ".");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/appointments/" + id;
    }

    @PostMapping("/{id}/cancel")
    public String cancelAppointment(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "reason", required = false) String reason,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.APPOINTMENT_MANAGE
        );

        try {
            appointmentService.cancelAppointment(currentUser.getUserId(), shop.organizationId(), id, reason);
            redirectAttributes.addFlashAttribute("successMessage", "Đã hủy lịch hẹn #" + id + ".");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/appointments/" + id;
    }

    @PostMapping("/{id}/staff")
    public String assignStaff(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam("employeeId") Long employeeId,
            @RequestParam(name = "role", defaultValue = "PRIMARY") StaffAssignmentRole role,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.APPOINTMENT_MANAGE
        );

        try {
            AppointmentStaffDto assigned = appointmentStaffService.assignStaff(
                    currentUser.getUserId(), shop.organizationId(), id, employeeId, role
            );
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Đã phân công nhân viên " + assigned.employeeName() + " (" + assigned.assignmentRole().getDisplayName() + ")."
            );
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/appointments/" + id;
    }

    @PostMapping("/{id}/staff/{assignmentId}/reassign")
    public String reassignStaff(
            @PathVariable Long id,
            @PathVariable Long assignmentId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam("newEmployeeId") Long newEmployeeId,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.APPOINTMENT_MANAGE
        );

        try {
            AppointmentStaffDto reassigned = appointmentStaffService.reassignStaff(
                    currentUser.getUserId(), shop.organizationId(), id, assignmentId, newEmployeeId
            );
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Đã đổi người phụ trách sang nhân viên " + reassigned.employeeName() + " và lưu lịch sử thay đổi."
            );
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/appointments/" + id;
    }

    @PostMapping("/{id}/staff/{assignmentId}/unassign")
    public String unassignStaff(
            @PathVariable Long id,
            @PathVariable Long assignmentId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = organizationAccessGuard.requirePermission(
                currentUser.getUserId(), shopOpt.get().organizationId(), OrganizationType.PET_SHOP, PermissionMatrix.APPOINTMENT_MANAGE
        );

        try {
            appointmentStaffService.unassignStaff(currentUser.getUserId(), shop.organizationId(), id, assignmentId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã gỡ phân công nhân viên và lưu lịch sử.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/appointments/" + id;
    }

    private void populateFormOptions(Long userId, OrganizationContext shop, Model model) {
        List<CustomerSummaryDto> customers = customerService.searchCustomers(
                userId, shop.organizationId(), CustomerStatus.ACTIVE, null
        );
        List<PetOption> petOptions = customers.stream()
                .flatMap(c -> petRepository.findByOrganizationIdAndCustomerId(shop.organizationId(), c.id())
                        .stream()
                        .filter(p -> p.getStatus() == PetStatus.ACTIVE)
                        .map(p -> toPetOption(c.id(), p)))
                .toList();
        List<CatalogItemDto> activeServices = catalogService.searchCatalog(
                userId, shop.organizationId(), "ALL", CatalogItemStatus.ACTIVE, null
        );
        List<EmployeeAvailabilityDto> staffOptions = appointmentStaffService.evaluateStaffAvailability(
                userId, shop.organizationId(), null, null, null
        );

        model.addAttribute("workspace", shop);
        model.addAttribute("customers", customers);
        model.addAttribute("petOptions", petOptions);
        model.addAttribute("activeServices", activeServices);
        model.addAttribute("staffOptions", staffOptions);
    }

    private PetOption toPetOption(Long customerId, Pet p) {
        String breedPart = p.getBreed() != null ? " – " + p.getBreed() : "";
        return new PetOption(p.getId(), customerId, p.getName() + " (" + p.getSpecies().getDisplayName() + breedPart + ")");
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
                    "Chức năng Lịch hẹn chỉ khả dụng khi bạn đang làm việc tại một cửa hàng thú cưng."
            );
            return Optional.empty();
        }
        return ctxOpt;
    }
}
