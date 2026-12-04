package com.pawcare.execution.controller;

import com.pawcare.appointment.entity.AppointmentStatus;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.execution.dto.AdHocStepForm;
import com.pawcare.execution.dto.AppointmentExecutionDto;
import com.pawcare.execution.dto.TodayExecutionItemDto;
import com.pawcare.execution.entity.CarePhotoType;
import com.pawcare.execution.service.CareExecutionService;
import com.pawcare.execution.service.CarePhotoService;
import com.pawcare.security.ActiveOrganizationResolver;
import com.pawcare.security.CustomUserDetails;
import com.pawcare.security.OrganizationContext;
import jakarta.servlet.http.HttpSession;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Controller
@RequestMapping("/shop/execution")
public class CareExecutionController {

    private final CareExecutionService careExecutionService;
    private final CarePhotoService carePhotoService;
    private final ActiveOrganizationResolver activeOrganizationResolver;

    public CareExecutionController(
            CareExecutionService careExecutionService,
            CarePhotoService carePhotoService,
            ActiveOrganizationResolver activeOrganizationResolver
    ) {
        this.careExecutionService = careExecutionService;
        this.carePhotoService = carePhotoService;
        this.activeOrganizationResolver = activeOrganizationResolver;
    }

    @GetMapping
    public String todayWorkQueue(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(name = "status", required = false) AppointmentStatus status,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        OrganizationContext shop = shopOpt.get();
        LocalDate selectedDate = date != null ? date : LocalDate.now();

        List<TodayExecutionItemDto> items = careExecutionService.listWorkQueue(
                currentUser.getUserId(), shop.organizationId(), selectedDate, status
        );

        model.addAttribute("pageTitle", "Công việc chăm sóc – " + shop.organizationName() + " – PawCare");
        model.addAttribute("workspace", shop);
        model.addAttribute("selectedDate", selectedDate);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("statuses", AppointmentStatus.values());
        model.addAttribute("items", items);
        return "execution/today";
    }

    @GetMapping("/{appointmentId}")
    public String viewExecutionDetail(
            @PathVariable Long appointmentId,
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

        try {
            AppointmentExecutionDto execution = careExecutionService.getExecutionDetail(
                    currentUser.getUserId(), shop.organizationId(), appointmentId
            );
            model.addAttribute("pageTitle", "Thực hiện lịch hẹn #" + appointmentId + " – PawCare");
            model.addAttribute("workspace", shop);
            model.addAttribute("execution", execution);
            model.addAttribute("carePhotos", carePhotoService.listPhotosForAppointment(
                    currentUser.getUserId(), shop.organizationId(), appointmentId
            ));
            model.addAttribute("photoTypes", CarePhotoType.values());
            model.addAttribute("adHocStepForm", new AdHocStepForm());
            return "execution/detail";
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/shop/execution";
        }
    }

    @PostMapping("/{appointmentId}/start")
    public String startAppointment(
            @PathVariable Long appointmentId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        try {
            careExecutionService.startAppointmentExecution(
                    currentUser.getUserId(), shopOpt.get().organizationId(), appointmentId
            );
            redirectAttributes.addFlashAttribute("successMessage", "Đã bắt đầu thực hiện lịch hẹn #" + appointmentId + ".");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/execution/" + appointmentId;
    }

    @PostMapping("/{appointmentId}/complete")
    public String completeAppointment(
            @PathVariable Long appointmentId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        try {
            careExecutionService.completeAppointmentExecution(
                    currentUser.getUserId(), shopOpt.get().organizationId(), appointmentId
            );
            redirectAttributes.addFlashAttribute("successMessage", "Đã hoàn thành lịch hẹn #" + appointmentId + " thành công!");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/execution/" + appointmentId;
    }

    @PostMapping("/{appointmentId}/steps/{stepId}/start")
    public String startStep(
            @PathVariable Long appointmentId,
            @PathVariable Long stepId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        try {
            careExecutionService.startStep(currentUser.getUserId(), shopOpt.get().organizationId(), appointmentId, stepId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã bắt đầu thực hiện bước.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/execution/" + appointmentId;
    }

    @PostMapping("/{appointmentId}/steps/{stepId}/complete")
    public String completeStep(
            @PathVariable Long appointmentId,
            @PathVariable Long stepId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "notes", required = false) String notes,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        try {
            careExecutionService.completeStep(currentUser.getUserId(), shopOpt.get().organizationId(), appointmentId, stepId, notes);
            redirectAttributes.addFlashAttribute("successMessage", "Đã hoàn thành bước thực hiện.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/execution/" + appointmentId;
    }

    @PostMapping("/{appointmentId}/steps/{stepId}/skip")
    public String skipStep(
            @PathVariable Long appointmentId,
            @PathVariable Long stepId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "reason", required = false) String reason,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        try {
            careExecutionService.skipStep(currentUser.getUserId(), shopOpt.get().organizationId(), appointmentId, stepId, reason);
            redirectAttributes.addFlashAttribute("successMessage", "Đã bỏ qua bước thực hiện và lưu ghi nhận.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/execution/" + appointmentId;
    }

    @PostMapping("/{appointmentId}/steps/{stepId}/notes")
    public String updateStepNotes(
            @PathVariable Long appointmentId,
            @PathVariable Long stepId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "notes", required = false) String notes,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        try {
            careExecutionService.updateStepNotes(currentUser.getUserId(), shopOpt.get().organizationId(), appointmentId, stepId, notes);
            redirectAttributes.addFlashAttribute("successMessage", "Đã lưu ghi chú cho bước thực hiện.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/execution/" + appointmentId;
    }

    @PostMapping("/{appointmentId}/tasks/{taskId}/ad-hoc")
    public String addAdHocStep(
            @PathVariable Long appointmentId,
            @PathVariable Long taskId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @ModelAttribute AdHocStepForm form,
            RedirectAttributes redirectAttributes
    ) {
        Optional<OrganizationContext> shopOpt = resolvePetShopOrRedirect(currentUser.getUserId(), session, redirectAttributes);
        if (shopOpt.isEmpty()) {
            return "redirect:/dashboard";
        }
        try {
            careExecutionService.addAdHocStep(currentUser.getUserId(), shopOpt.get().organizationId(), appointmentId, taskId, form);
            redirectAttributes.addFlashAttribute("successMessage", "Đã thêm bước phát sinh vào checklist.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/shop/execution/" + appointmentId;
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
                    "Chức năng Thực hiện công việc chỉ khả dụng khi bạn đang làm việc tại một cửa hàng thú cưng."
            );
            return Optional.empty();
        }
        return ctxOpt;
    }
}
