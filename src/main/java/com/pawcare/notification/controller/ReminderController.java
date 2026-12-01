package com.pawcare.notification.controller;

import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.household.dto.HouseholdDetailDto;
import com.pawcare.household.service.HouseholdService;
import com.pawcare.notification.dto.ReminderDto;
import com.pawcare.notification.dto.ReminderForm;
import com.pawcare.notification.entity.ReminderSourceType;
import com.pawcare.notification.entity.ReminderStatus;
import com.pawcare.notification.service.ReminderService;
import com.pawcare.pet.dto.PetSummaryDto;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.service.PetService;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Controller
@RequestMapping("/reminders")
public class ReminderController {

    private final ReminderService reminderService;
    private final HouseholdService householdService;
    private final PetService petService;
    private final ActiveHouseholdResolver activeHouseholdResolver;

    public ReminderController(
            ReminderService reminderService,
            HouseholdService householdService,
            PetService petService,
            ActiveHouseholdResolver activeHouseholdResolver
    ) {
        this.reminderService = reminderService;
        this.householdService = householdService;
        this.petService = petService;
        this.activeHouseholdResolver = activeHouseholdResolver;
    }

    @GetMapping
    public String listReminders(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "status", required = false) ReminderStatus status,
            @RequestParam(name = "sourceType", required = false) ReminderSourceType sourceType,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<Long> hhOpt = activeHouseholdResolver.resolveActiveHouseholdId(currentUser.getUserId(), session);
        if (hhOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute("warningMessage",
                    "Hãy tạo hoặc tham gia một hộ gia đình trước khi quản lý nhắc nhở.");
            return "redirect:/households";
        }

        Long householdId = hhOpt.get();
        HouseholdDetailDto household = householdService.getHouseholdDetail(currentUser.getUserId(), householdId);
        List<ReminderDto> reminders = reminderService.listReminders(
                currentUser.getUserId(), householdId, status, sourceType
        );

        model.addAttribute("pageTitle", "Quản lý nhắc nhở – PawCare");
        model.addAttribute("household", household);
        model.addAttribute("reminders", reminders);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("selectedSourceType", sourceType);
        model.addAttribute("statusOptions", ReminderStatus.values());
        model.addAttribute("sourceTypeOptions", ReminderSourceType.values());
        return "reminder/list";
    }

    @GetMapping("/new")
    public String showCreateForm(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<Long> hhOpt = activeHouseholdResolver.resolveActiveHouseholdId(currentUser.getUserId(), session);
        if (hhOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute("warningMessage",
                    "Hãy tạo hoặc tham gia một hộ gia đình trước khi tạo nhắc nhở.");
            return "redirect:/households";
        }

        Long householdId = hhOpt.get();
        HouseholdDetailDto household = householdService.getHouseholdDetail(currentUser.getUserId(), householdId);
        if (household.isLocked()) {
            redirectAttributes.addFlashAttribute("warningMessage",
                    "Hộ gia đình đang tạm khóa nên không thể tạo nhắc nhở mới.");
            return "redirect:/reminders";
        }

        List<PetSummaryDto> pets = petService.listPets(currentUser.getUserId(), householdId, PetStatus.ACTIVE, null, null);
        ReminderForm form = new ReminderForm();
        form.setTriggerDate(LocalDate.now());
        form.setRecipientUserId(currentUser.getUserId());

        populateFormModel(model, household, pets, form, false, null);
        return "reminder/form";
    }

    @PostMapping
    public String createReminder(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @Valid @ModelAttribute("reminderForm") ReminderForm reminderForm,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<Long> hhOpt = activeHouseholdResolver.resolveActiveHouseholdId(currentUser.getUserId(), session);
        if (hhOpt.isEmpty()) {
            throw new AccessDeniedHouseholdException("Bạn chưa thuộc hộ gia đình nào đang hoạt động.");
        }

        Long householdId = hhOpt.get();
        HouseholdDetailDto household = householdService.getHouseholdDetail(currentUser.getUserId(), householdId);
        List<PetSummaryDto> pets = petService.listPets(currentUser.getUserId(), householdId, PetStatus.ACTIVE, null, null);

        if (bindingResult.hasErrors()) {
            populateFormModel(model, household, pets, reminderForm, false, null);
            return "reminder/form";
        }

        try {
            reminderService.createReminder(currentUser.getUserId(), householdId, reminderForm);
            redirectAttributes.addFlashAttribute("successMessage", "Đã tạo nhắc nhở thành công.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/reminders";
    }

    @GetMapping("/{id}/edit")
    public String showEditForm(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        ReminderDto reminder = reminderService.getReminderDetail(currentUser.getUserId(), id);
        if (!reminder.canManage()) {
            throw new AccessDeniedHouseholdException("Bạn không có quyền chỉnh sửa nhắc nhở này.");
        }
        if (!reminder.isPending()) {
            redirectAttributes.addFlashAttribute("warningMessage",
                    "Chỉ có thể chỉnh sửa nhắc nhở đang ở trạng thái Chờ nhắc.");
            return "redirect:/reminders";
        }

        HouseholdDetailDto household = householdService.getHouseholdDetail(currentUser.getUserId(), reminder.householdId());
        List<PetSummaryDto> pets = petService.listPets(currentUser.getUserId(), reminder.householdId(), PetStatus.ACTIVE, null, null);

        populateFormModel(model, household, pets, reminder.toForm(), true, id);
        return "reminder/form";
    }

    @PostMapping("/{id}/edit")
    public String updateReminder(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @Valid @ModelAttribute("reminderForm") ReminderForm reminderForm,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        ReminderDto existing = reminderService.getReminderDetail(currentUser.getUserId(), id);
        if (!existing.canManage()) {
            throw new AccessDeniedHouseholdException("Bạn không có quyền chỉnh sửa nhắc nhở này.");
        }

        if (bindingResult.hasErrors()) {
            HouseholdDetailDto household = householdService.getHouseholdDetail(currentUser.getUserId(), existing.householdId());
            List<PetSummaryDto> pets = petService.listPets(currentUser.getUserId(), existing.householdId(), PetStatus.ACTIVE, null, null);
            populateFormModel(model, household, pets, reminderForm, true, id);
            return "reminder/form";
        }

        try {
            reminderService.updateReminder(currentUser.getUserId(), id, reminderForm);
            redirectAttributes.addFlashAttribute("successMessage", "Cập nhật thời gian & nội dung nhắc nhở thành công.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/reminders";
    }

    @PostMapping("/{id}/cancel")
    public String cancelReminder(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            reminderService.cancelReminder(currentUser.getUserId(), id);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã hủy nhắc nhở. Hệ thống sẽ không gửi thông báo cho mục này.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/reminders";
    }

    private void populateFormModel(
            Model model,
            HouseholdDetailDto household,
            List<PetSummaryDto> pets,
            ReminderForm form,
            boolean isEdit,
            Long reminderId
    ) {
        model.addAttribute("pageTitle", isEdit ? "Chỉnh sửa nhắc nhở – PawCare" : "Tạo nhắc nhở mới – PawCare");
        model.addAttribute("household", household);
        model.addAttribute("pets", pets);
        model.addAttribute("reminderForm", form);
        model.addAttribute("isEdit", isEdit);
        model.addAttribute("reminderId", reminderId);
        model.addAttribute("sourceTypeOptions", ReminderSourceType.values());
    }
}
