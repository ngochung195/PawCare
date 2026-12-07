package com.pawcare.care.controller;

import com.pawcare.care.dto.CareLogDto;
import com.pawcare.care.dto.CareTaskChecklistResponse;
import com.pawcare.care.dto.CareTaskDto;
import com.pawcare.care.dto.CareTaskForm;
import com.pawcare.care.dto.CareTaskItemDto;
import com.pawcare.care.dto.CareTaskPhotoDto;
import com.pawcare.care.dto.CompleteTaskForm;
import com.pawcare.care.dto.HouseholdJournalDetailDto;
import com.pawcare.care.dto.HouseholdJournalEntryDto;
import com.pawcare.care.dto.WeeklyDayScheduleDto;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.entity.CareTaskType;
import com.pawcare.care.entity.RecurrenceType;
import com.pawcare.care.entity.TaskPriority;
import com.pawcare.care.service.CareLogService;
import com.pawcare.care.service.CareTaskPhotoService;
import com.pawcare.care.service.CareTaskService;
import com.pawcare.care.service.CareTaskStepService;
import com.pawcare.catalog.dto.CatalogItemDto;
import com.pawcare.catalog.service.CareTaskCatalogService;
import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.household.dto.HouseholdDetailDto;
import com.pawcare.household.service.HouseholdService;
import com.pawcare.pet.dto.PetSummaryDto;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.service.PetService;
import com.pawcare.security.ActiveHouseholdResolver;
import com.pawcare.security.CustomUserDetails;
import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PessimisticLockException;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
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

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/care")
public class CareController {

    private final CareTaskService careTaskService;
    private final CareLogService careLogService;
    private final CareTaskStepService careTaskStepService;
    private final CareTaskPhotoService careTaskPhotoService;
    private final CareTaskCatalogService catalogService;
    private final HouseholdService householdService;
    private final PetService petService;
    private final ActiveHouseholdResolver activeHouseholdResolver;

    public CareController(
            CareTaskService careTaskService,
            CareLogService careLogService,
            CareTaskStepService careTaskStepService,
            CareTaskPhotoService careTaskPhotoService,
            CareTaskCatalogService catalogService,
            HouseholdService householdService,
            PetService petService,
            ActiveHouseholdResolver activeHouseholdResolver
    ) {
        this.careTaskService = careTaskService;
        this.careLogService = careLogService;
        this.careTaskStepService = careTaskStepService;
        this.careTaskPhotoService = careTaskPhotoService;
        this.catalogService = catalogService;
        this.householdService = householdService;
        this.petService = petService;
        this.activeHouseholdResolver = activeHouseholdResolver;
    }

    @GetMapping
    public String dailySchedule(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(name = "petId", required = false) Long petId,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<Long> hhOpt = activeHouseholdResolver.resolveActiveHouseholdId(currentUser.getUserId(), session);
        if (hhOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute("warningMessage",
                    "Hãy tạo hoặc tham gia một hộ gia đình trước khi quản lý lịch chăm sóc.");
            return "redirect:/households";
        }

        Long householdId = hhOpt.get();
        LocalDate selectedDate = date == null ? LocalDate.now() : date;
        HouseholdDetailDto household = householdService.getHouseholdDetail(currentUser.getUserId(), householdId);
        List<PetSummaryDto> pets = petService.listPets(currentUser.getUserId(), householdId, PetStatus.ACTIVE, null, null);
        List<CareTaskDto> tasks = careTaskService.getDailyTasks(currentUser.getUserId(), householdId, selectedDate, petId);

        model.addAttribute("pageTitle", "Lịch chăm sóc hôm nay – PawCare");
        model.addAttribute("household", household);
        model.addAttribute("pets", pets);
        model.addAttribute("tasks", tasks);
        model.addAttribute("selectedDate", selectedDate);
        model.addAttribute("prevDate", selectedDate.minusDays(1));
        model.addAttribute("nextDate", selectedDate.plusDays(1));
        model.addAttribute("selectedPetId", petId);
        model.addAttribute("activeCareTab", "daily");
        return "care/schedule";
    }

    @GetMapping("/weekly")
    public String weeklySchedule(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(name = "petId", required = false) Long petId,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<Long> hhOpt = activeHouseholdResolver.resolveActiveHouseholdId(currentUser.getUserId(), session);
        if (hhOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute("warningMessage",
                    "Hãy tạo hoặc tham gia một hộ gia đình trước khi xem lịch tuần.");
            return "redirect:/households";
        }

        Long householdId = hhOpt.get();
        LocalDate anchor = date == null ? LocalDate.now() : date;
        LocalDate weekStart = anchor.with(DayOfWeek.MONDAY);
        HouseholdDetailDto household = householdService.getHouseholdDetail(currentUser.getUserId(), householdId);
        List<PetSummaryDto> pets = petService.listPets(currentUser.getUserId(), householdId, PetStatus.ACTIVE, null, null);
        List<WeeklyDayScheduleDto> weekDays = careTaskService.getWeeklySchedule(currentUser.getUserId(), householdId, weekStart, petId);

        model.addAttribute("pageTitle", "Lịch chăm sóc theo tuần – PawCare");
        model.addAttribute("household", household);
        model.addAttribute("pets", pets);
        model.addAttribute("weekDays", weekDays);
        model.addAttribute("weekStart", weekStart);
        model.addAttribute("weekEnd", weekStart.plusDays(6));
        model.addAttribute("prevWeek", weekStart.minusWeeks(1));
        model.addAttribute("nextWeek", weekStart.plusWeeks(1));
        model.addAttribute("selectedPetId", petId);
        model.addAttribute("activeCareTab", "weekly");
        return "care/weekly";
    }

    @GetMapping("/tasks")
    public String listAllTasks(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "petId", required = false) Long petId,
            @RequestParam(name = "status", required = false) CareTaskStatus status,
            @RequestParam(name = "type", required = false) CareTaskType taskType,
            @RequestParam(name = "assignedToId", required = false) Long assignedToId,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<Long> hhOpt = activeHouseholdResolver.resolveActiveHouseholdId(currentUser.getUserId(), session);
        if (hhOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute("warningMessage",
                    "Hãy tạo hoặc tham gia một hộ gia đình trước khi xem danh sách công việc.");
            return "redirect:/households";
        }

        Long householdId = hhOpt.get();
        HouseholdDetailDto household = householdService.getHouseholdDetail(currentUser.getUserId(), householdId);
        List<PetSummaryDto> pets = petService.listPets(currentUser.getUserId(), householdId, PetStatus.ACTIVE, null, null);
        List<CareTaskDto> tasks = careTaskService.listTasks(
                currentUser.getUserId(), householdId, petId, status, taskType, assignedToId
        );

        model.addAttribute("pageTitle", "Tất cả lịch chăm sóc – PawCare");
        model.addAttribute("household", household);
        model.addAttribute("pets", pets);
        model.addAttribute("tasks", tasks);
        model.addAttribute("selectedPetId", petId);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("selectedType", taskType);
        model.addAttribute("selectedAssignedToId", assignedToId);
        model.addAttribute("statusOptions", CareTaskStatus.values());
        model.addAttribute("taskTypeOptions", CareTaskType.values());
        model.addAttribute("activeCareTab", "tasks");
        return "care/tasks";
    }

    @GetMapping("/tasks/new")
    public String showCreateTaskForm(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "petId", required = false) Long petId,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<Long> hhOpt = activeHouseholdResolver.resolveActiveHouseholdId(currentUser.getUserId(), session);
        if (hhOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute("warningMessage",
                    "Hãy tạo hoặc tham gia một hộ gia đình trước khi tạo lịch chăm sóc.");
            return "redirect:/households";
        }

        Long householdId = hhOpt.get();
        HouseholdDetailDto household = householdService.getHouseholdDetail(currentUser.getUserId(), householdId);
        if (household.isLocked()) {
            redirectAttributes.addFlashAttribute("warningMessage",
                    "Hộ gia đình đang tạm khóa nên không thể tạo lịch chăm sóc mới.");
            return "redirect:/care";
        }

        List<PetSummaryDto> pets = petService.listPets(currentUser.getUserId(), householdId, PetStatus.ACTIVE, null, null);
        if (pets.isEmpty()) {
            redirectAttributes.addFlashAttribute("warningMessage",
                    "Hãy thêm ít nhất một thú cưng đang hoạt động trước khi tạo lịch chăm sóc.");
            return "redirect:/pets";
        }

        CareTaskForm form = new CareTaskForm();
        form.setStartDate(LocalDate.now());
        if (petId != null) {
            form.setPetId(petId);
        } else {
            form.setPetId(pets.get(0).id());
        }

        populateTaskFormModel(model, household, pets, form, false, null, List.of());
        return "care/task-form";
    }

    @PostMapping("/tasks")
    public String createTask(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @Valid @ModelAttribute("taskForm") CareTaskForm taskForm,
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
            populateTaskFormModel(model, household, pets, taskForm, false, null, List.of());
            return "care/task-form";
        }

        try {
            CareTaskDto created = careTaskService.createTask(currentUser.getUserId(), householdId, taskForm);
            redirectAttributes.addFlashAttribute("successMessage", "Đã tạo lịch chăm sóc thành công.");
            return "redirect:/care/tasks/" + created.id();
        } catch (BusinessRuleException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            populateTaskFormModel(model, household, pets, taskForm, false, null, List.of());
            return "care/task-form";
        } catch (PessimisticLockingFailureException | PessimisticLockException | LockTimeoutException ex) {
            model.addAttribute("errorMessage",
                    "Hệ thống đang xử lý một thao tác phân công khác cho người phụ trách này. Vui lòng thử lại sau giây lát.");
            populateTaskFormModel(model, household, pets, taskForm, false, null, List.of());
            return "care/task-form";
        } catch (ObjectOptimisticLockingFailureException | OptimisticLockException ex) {
            model.addAttribute("errorMessage",
                    "Dữ liệu lịch chăm sóc vừa thay đổi bởi thao tác khác. Vui lòng kiểm tra lại và thử lại.");
            populateTaskFormModel(model, household, pets, taskForm, false, null, List.of());
            return "care/task-form";
        }
    }

    @GetMapping("/tasks/{id}")
    public String viewTaskDetail(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            Model model
    ) {
        CareTaskDto task = careTaskService.getTaskDetail(currentUser.getUserId(), id);
        HouseholdDetailDto household = householdService.getHouseholdDetail(currentUser.getUserId(), task.householdId());
        List<CareLogDto> logs = careLogService.listLogsForTask(currentUser.getUserId(), id);
        CareTaskChecklistResponse checklist = careTaskStepService.getChecklist(
                currentUser.getUserId(), task.householdId(), id
        );
        List<CareTaskPhotoDto> photos = careTaskPhotoService.listPhotosForTask(
                currentUser.getUserId(), task.householdId(), id
        );

        CompleteTaskForm completeForm = new CompleteTaskForm();
        completeForm.setOccurrenceDate(task.nextOccurrenceDate());

        model.addAttribute("pageTitle", task.title() + " – Lịch chăm sóc – PawCare");
        model.addAttribute("household", household);
        model.addAttribute("task", task);
        model.addAttribute("checklist", checklist);
        model.addAttribute("photos", photos);
        model.addAttribute("logs", logs);
        model.addAttribute("completeForm", completeForm);
        model.addAttribute("activeCareTab", "tasks");
        return "care/task-detail";
    }

    @GetMapping("/tasks/{id}/edit")
    public String showEditTaskForm(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        CareTaskDto task = careTaskService.getTaskDetail(currentUser.getUserId(), id);
        if (!task.canManage()) {
            throw new AccessDeniedHouseholdException("Bạn không có quyền chỉnh sửa lịch chăm sóc này.");
        }
        if (!task.isPending()) {
            redirectAttributes.addFlashAttribute("warningMessage",
                    "Chỉ có thể chỉnh sửa công việc đang ở trạng thái Chờ thực hiện.");
            return "redirect:/care/tasks/" + id;
        }

        HouseholdDetailDto household = householdService.getHouseholdDetail(currentUser.getUserId(), task.householdId());
        List<PetSummaryDto> pets = petService.listPets(currentUser.getUserId(), task.householdId(), PetStatus.ACTIVE, null, null);

        populateTaskFormModel(model, household, pets, task.toForm(), true, id, task.items());
        return "care/task-form";
    }

    @PostMapping("/tasks/{id}/edit")
    public String updateTask(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @Valid @ModelAttribute("taskForm") CareTaskForm taskForm,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        CareTaskDto existing = careTaskService.getTaskDetail(currentUser.getUserId(), id);
        if (!existing.canManage()) {
            throw new AccessDeniedHouseholdException("Bạn không có quyền chỉnh sửa lịch chăm sóc này.");
        }

        if (bindingResult.hasErrors()) {
            HouseholdDetailDto household = householdService.getHouseholdDetail(currentUser.getUserId(), existing.householdId());
            List<PetSummaryDto> pets = petService.listPets(currentUser.getUserId(), existing.householdId(), PetStatus.ACTIVE, null, null);
            populateTaskFormModel(model, household, pets, taskForm, true, id, existing.items());
            return "care/task-form";
        }

        try {
            careTaskService.updateTask(currentUser.getUserId(), id, taskForm);
            redirectAttributes.addFlashAttribute("successMessage", "Cập nhật lịch chăm sóc thành công.");
            return "redirect:/care/tasks/" + id;
        } catch (BusinessRuleException ex) {
            HouseholdDetailDto household = householdService.getHouseholdDetail(currentUser.getUserId(), existing.householdId());
            List<PetSummaryDto> pets = petService.listPets(currentUser.getUserId(), existing.householdId(), PetStatus.ACTIVE, null, null);
            model.addAttribute("errorMessage", ex.getMessage());
            populateTaskFormModel(model, household, pets, taskForm, true, id, existing.items());
            return "care/task-form";
        } catch (ObjectOptimisticLockingFailureException | OptimisticLockException ex) {
            HouseholdDetailDto household = householdService.getHouseholdDetail(currentUser.getUserId(), existing.householdId());
            List<PetSummaryDto> pets = petService.listPets(currentUser.getUserId(), existing.householdId(), PetStatus.ACTIVE, null, null);
            model.addAttribute("errorMessage",
                    "Lịch chăm sóc này vừa được thành viên khác cập nhật. Vui lòng tải lại trang và thử lại.");
            populateTaskFormModel(model, household, pets, taskForm, true, id, existing.items());
            return "care/task-form";
        } catch (PessimisticLockingFailureException | PessimisticLockException | LockTimeoutException ex) {
            HouseholdDetailDto household = householdService.getHouseholdDetail(currentUser.getUserId(), existing.householdId());
            List<PetSummaryDto> pets = petService.listPets(currentUser.getUserId(), existing.householdId(), PetStatus.ACTIVE, null, null);
            model.addAttribute("errorMessage",
                    "Hệ thống đang xử lý một thao tác phân công khác cho người phụ trách này. Vui lòng thử lại sau giây lát.");
            populateTaskFormModel(model, household, pets, taskForm, true, id, existing.items());
            return "care/task-form";
        }
    }

    @PostMapping("/tasks/{id}/assign")
    public String assignTask(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @RequestParam(name = "assignedToUserId", required = false) Long assignedToUserId,
            RedirectAttributes redirectAttributes
    ) {
        try {
            careTaskService.assignTask(currentUser.getUserId(), id, assignedToUserId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật người phụ trách công việc.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        } catch (ObjectOptimisticLockingFailureException | OptimisticLockException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Lịch chăm sóc này vừa được thành viên khác cập nhật. Vui lòng tải lại trang và thử lại.");
        } catch (PessimisticLockingFailureException | PessimisticLockException | LockTimeoutException ex) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Hệ thống đang xử lý một thao tác phân công khác cho người phụ trách này. Vui lòng thử lại sau giây lát.");
        }
        return "redirect:/care/tasks/" + id;
    }

    @PostMapping("/tasks/{id}/complete")
    public String completeTask(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @Valid @ModelAttribute("completeForm") CompleteTaskForm completeForm,
            BindingResult bindingResult,
            @RequestParam(name = "returnTo", required = false) String returnTo,
            RedirectAttributes redirectAttributes
    ) {
        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Ghi chú thực hiện không hợp lệ (tối đa 1000 ký tự).");
            return resolveReturnRedirect(id, returnTo);
        }

        try {
            careTaskService.completeTask(
                    currentUser.getUserId(), id, completeForm.getOccurrenceDate(), completeForm.getNotes()
            );
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã ghi nhận hoàn thành và lưu nhật ký chăm sóc mới.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return resolveReturnRedirect(id, returnTo);
    }

    @PostMapping("/tasks/{id}/miss")
    public String markMissed(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @RequestParam(name = "occurrenceDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate occurrenceDate,
            @RequestParam(name = "notes", required = false) String notes,
            RedirectAttributes redirectAttributes
    ) {
        try {
            careTaskService.markMissed(currentUser.getUserId(), id, occurrenceDate, notes);
            redirectAttributes.addFlashAttribute("warningMessage",
                    "Đã ghi nhận lần chăm sóc bị bỏ lỡ vào nhật ký.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/care/tasks/" + id;
    }

    @PostMapping("/tasks/{id}/cancel")
    public String cancelTask(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes
    ) {
        try {
            careTaskService.cancelTask(currentUser.getUserId(), id);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã hủy lịch chăm sóc. Công việc này sẽ không tiếp tục sinh lịch mới.");
        } catch (BusinessRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/care/tasks/" + id;
    }

    @GetMapping("/logs")
    public String listCareLogs(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            @RequestParam(name = "petId", required = false) Long petId,
            @RequestParam(name = "status", required = false) CareTaskStatus status,
            @RequestParam(name = "type", required = false) CareTaskType taskType,
            @RequestParam(name = "performedById", required = false) Long performedById,
            @RequestParam(name = "from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(name = "to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "onlyWithPhotos", defaultValue = "false") boolean onlyWithPhotos,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "10") int size,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<Long> hhOpt = activeHouseholdResolver.resolveActiveHouseholdId(currentUser.getUserId(), session);
        if (hhOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute("warningMessage",
                    "Hãy tạo hoặc tham gia một hộ gia đình trước khi xem nhật ký chăm sóc.");
            return "redirect:/households";
        }

        Long householdId = hhOpt.get();
        HouseholdDetailDto household = householdService.getHouseholdDetail(currentUser.getUserId(), householdId);
        List<PetSummaryDto> pets = petService.listPets(currentUser.getUserId(), householdId, PetStatus.ACTIVE, null, null);

        LocalDate safeFrom = fromDate;
        LocalDate safeTo = toDate;
        if (safeFrom != null && safeTo != null && safeFrom.isAfter(safeTo)) {
            model.addAttribute("warningMessage", "Ngày bắt đầu không được sau ngày kết thúc. Hệ thống đã tự động hoán đổi khoảng thời gian.");
            LocalDate tmp = safeFrom;
            safeFrom = safeTo;
            safeTo = tmp;
        }

        Page<HouseholdJournalEntryDto> journalPage = careLogService.searchJournalEntriesPage(
                currentUser.getUserId(),
                householdId,
                petId,
                status,
                taskType,
                performedById,
                safeFrom,
                safeTo,
                keyword,
                onlyWithPhotos,
                page,
                size
        );
        long totalHouseholdLogs = careLogService.countHouseholdLogs(currentUser.getUserId(), householdId);
        boolean hasActiveFilters = petId != null
                || status != null
                || taskType != null
                || performedById != null
                || safeFrom != null
                || safeTo != null
                || (keyword != null && !keyword.isBlank())
                || onlyWithPhotos;

        model.addAttribute("pageTitle", "Nhật ký chăm sóc – PawCare");
        model.addAttribute("household", household);
        model.addAttribute("pets", pets);
        model.addAttribute("journalPage", journalPage);
        model.addAttribute("entries", journalPage.getContent());
        model.addAttribute("totalHouseholdLogs", totalHouseholdLogs);
        model.addAttribute("hasActiveFilters", hasActiveFilters);
        model.addAttribute("taskTypeOptions", CareTaskType.values());
        model.addAttribute("selectedPetId", petId);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("selectedType", taskType);
        model.addAttribute("selectedPerformedById", performedById);
        model.addAttribute("fromDate", safeFrom);
        model.addAttribute("toDate", safeTo);
        model.addAttribute("keyword", keyword);
        model.addAttribute("onlyWithPhotos", onlyWithPhotos);
        model.addAttribute("pageSize", journalPage.getSize());
        model.addAttribute("activeCareTab", "logs");
        return "care/logs";
    }

    @GetMapping("/logs/{logId}")
    public String viewCareLogDetail(
            @PathVariable Long logId,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            HttpSession session,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        Optional<Long> hhOpt = activeHouseholdResolver.resolveActiveHouseholdId(currentUser.getUserId(), session);
        if (hhOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute("warningMessage",
                    "Hãy tạo hoặc tham gia một hộ gia đình trước khi xem chi tiết nhật ký chăm sóc.");
            return "redirect:/households";
        }

        Long householdId = hhOpt.get();
        HouseholdDetailDto household = householdService.getHouseholdDetail(currentUser.getUserId(), householdId);
        HouseholdJournalDetailDto journal = careLogService.getJournalDetail(currentUser.getUserId(), householdId, logId);

        model.addAttribute("pageTitle", journal.taskTitleSnapshot() + " – Nhật ký chăm sóc – PawCare");
        model.addAttribute("household", household);
        model.addAttribute("journal", journal);
        model.addAttribute("activeCareTab", "logs");
        return "care/log-detail";
    }

    private String resolveReturnRedirect(Long taskId, String returnTo) {
        if ("daily".equals(returnTo)) {
            return "redirect:/care";
        }
        if ("weekly".equals(returnTo)) {
            return "redirect:/care/weekly";
        }
        return "redirect:/care/tasks/" + taskId;
    }

    private void populateTaskFormModel(
            Model model,
            HouseholdDetailDto household,
            List<PetSummaryDto> pets,
            CareTaskForm form,
            boolean isEdit,
            Long taskId,
            List<CareTaskItemDto> existingItems
    ) {
        List<CatalogItemDto> householdCatalogs = catalogService.listActiveHouseholdCatalogs();
        List<CatalogItemDto> dailyCatalogs = householdCatalogs.stream()
                .filter(c -> c.code() != null && c.code().startsWith("HH-"))
                .toList();
        List<CatalogItemDto> groomingCatalogs = householdCatalogs.stream()
                .filter(c -> c.code() == null || !c.code().startsWith("HH-"))
                .toList();

        Set<Long> activeCatalogIds = householdCatalogs.stream()
                .map(CatalogItemDto::id)
                .collect(Collectors.toSet());
        List<CareTaskItemDto> preservedSnapshotItems = existingItems == null ? List.of()
                : existingItems.stream()
                .filter(i -> i.catalogId() == null || !activeCatalogIds.contains(i.catalogId()))
                .toList();

        model.addAttribute("pageTitle", isEdit ? "Chỉnh sửa lịch chăm sóc – PawCare" : "Tạo lịch chăm sóc mới – PawCare");
        model.addAttribute("household", household);
        model.addAttribute("pets", pets);
        model.addAttribute("taskForm", form);
        model.addAttribute("isEdit", isEdit);
        model.addAttribute("taskId", taskId);
        model.addAttribute("householdCatalogs", householdCatalogs);
        model.addAttribute("dailyCatalogs", dailyCatalogs);
        model.addAttribute("groomingCatalogs", groomingCatalogs);
        model.addAttribute("preservedSnapshotItems", preservedSnapshotItems);
        model.addAttribute("taskTypeOptions", CareTaskType.values());
        model.addAttribute("priorityOptions", TaskPriority.values());
        model.addAttribute("recurrenceOptions", RecurrenceType.values());
        model.addAttribute("activeCareTab", "tasks");
    }
}
