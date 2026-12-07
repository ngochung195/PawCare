package com.pawcare.care.service;

import com.pawcare.care.dto.CareLogDto;
import com.pawcare.care.dto.CareTaskDto;
import com.pawcare.care.dto.CareTaskForm;
import com.pawcare.care.dto.WeeklyDayScheduleDto;
import com.pawcare.care.entity.CareLog;
import com.pawcare.care.entity.CareTask;
import com.pawcare.care.entity.CareTaskItem;
import com.pawcare.care.entity.CareTaskPhoto;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.entity.CareTaskType;
import com.pawcare.care.entity.RecurrenceType;
import com.pawcare.care.repository.CareLogRepository;
import com.pawcare.care.repository.CareTaskItemRepository;
import com.pawcare.care.repository.CareTaskPhotoRepository;
import com.pawcare.care.repository.CareTaskRepository;
import com.pawcare.catalog.entity.CareTaskCatalog;
import com.pawcare.catalog.entity.CatalogAudienceScope;
import com.pawcare.catalog.entity.CatalogItemStatus;
import com.pawcare.catalog.repository.CareTaskCatalogRepository;
import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.household.repository.HouseholdMemberRepository;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.security.HouseholdAccessGuard;
import com.pawcare.user.entity.User;
import com.pawcare.user.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class CareTaskService {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int DEFAULT_LEGACY_DURATION_MINUTES = 30;
    private static final int MAX_TITLE_LENGTH = 150;
    private static final int MAX_ITEMS_SUMMARY_LENGTH = 500;

    private final CareTaskRepository careTaskRepository;
    private final CareTaskItemRepository careTaskItemRepository;
    private final CareTaskCatalogRepository catalogRepository;
    private final CareLogRepository careLogRepository;
    private final CareTaskPhotoRepository careTaskPhotoRepository;
    private final PetRepository petRepository;
    private final UserRepository userRepository;
    private final HouseholdMemberRepository householdMemberRepository;
    private final HouseholdAccessGuard accessGuard;
    private final RecurrenceCalculator recurrenceCalculator;
    private final CareScheduleAvailabilityService availabilityService;
    private final CareTaskStepService careTaskStepService;

    public CareTaskService(
            CareTaskRepository careTaskRepository,
            CareTaskItemRepository careTaskItemRepository,
            CareTaskCatalogRepository catalogRepository,
            CareLogRepository careLogRepository,
            CareTaskPhotoRepository careTaskPhotoRepository,
            PetRepository petRepository,
            UserRepository userRepository,
            HouseholdMemberRepository householdMemberRepository,
            HouseholdAccessGuard accessGuard,
            RecurrenceCalculator recurrenceCalculator,
            CareScheduleAvailabilityService availabilityService,
            CareTaskStepService careTaskStepService
    ) {
        this.careTaskRepository = careTaskRepository;
        this.careTaskItemRepository = careTaskItemRepository;
        this.catalogRepository = catalogRepository;
        this.careLogRepository = careLogRepository;
        this.careTaskPhotoRepository = careTaskPhotoRepository;
        this.petRepository = petRepository;
        this.userRepository = userRepository;
        this.householdMemberRepository = householdMemberRepository;
        this.accessGuard = accessGuard;
        this.recurrenceCalculator = recurrenceCalculator;
        this.availabilityService = availabilityService;
        this.careTaskStepService = careTaskStepService;
    }

    public List<CareTaskDto> listTasks(
            Long userId,
            Long householdId,
            Long petId,
            CareTaskStatus status,
            CareTaskType taskType,
            Long assignedToId
    ) {
        HouseholdMember membership = accessGuard.requireMemberAllowLocked(userId, householdId);
        List<CareTask> tasks = careTaskRepository.searchTasks(householdId, petId, status, taskType, assignedToId);
        return toTaskDtos(tasks, membership);
    }

    public List<CareTaskDto> getDailyTasks(Long userId, Long householdId, LocalDate date, Long petId) {
        HouseholdMember membership = accessGuard.requireMemberAllowLocked(userId, householdId);
        LocalDate effectiveDate = date == null ? LocalDate.now() : date;

        List<CareTask> candidates = careTaskRepository.findPendingTasksUpToDate(householdId, effectiveDate, petId)
                .stream()
                .filter(task -> isDueOnOrOverdueForDay(task, effectiveDate))
                .toList();
        return toTaskDtos(candidates, membership);
    }

    public List<WeeklyDayScheduleDto> getWeeklySchedule(Long userId, Long householdId, LocalDate weekAnchor, Long petId) {
        HouseholdMember membership = accessGuard.requireMemberAllowLocked(userId, householdId);
        LocalDate anchor = weekAnchor == null ? LocalDate.now() : weekAnchor;
        LocalDate monday = anchor.with(DayOfWeek.MONDAY);
        LocalDate sunday = monday.plusDays(6);
        LocalDate today = LocalDate.now();

        List<CareTask> candidates = careTaskRepository.findPendingTasksUpToDate(householdId, sunday, petId);
        Map<Long, List<CareTaskItem>> itemsByTaskId = loadItemsByTaskIds(candidates);

        List<WeeklyDayScheduleDto> days = new ArrayList<>(7);
        for (int i = 0; i < 7; i++) {
            LocalDate currentDay = monday.plusDays(i);
            List<CareTaskDto> dayTasks = candidates.stream()
                    .filter(task -> recurrenceCalculator.occursOnDate(task, currentDay))
                    .map(task -> CareTaskDto.from(
                            task,
                            canManageTask(membership, task),
                            itemsByTaskId.getOrDefault(task.getId(), List.of())
                    ))
                    .toList();
            days.add(new WeeklyDayScheduleDto(
                    currentDay,
                    vietnameseDayLabel(currentDay.getDayOfWeek()),
                    currentDay.equals(today),
                    dayTasks
            ));
        }
        return days;
    }

    public CareTaskDto getTaskDetail(Long userId, Long taskId) {
        CareTask task = findTaskOrThrow(taskId);
        HouseholdMember membership = accessGuard.requireMemberAllowLocked(userId, task.getHousehold().getId());
        List<CareTaskItem> items = careTaskItemRepository.findByCareTaskIdOrderBySortOrder(task.getId());
        return CareTaskDto.from(task, canManageTask(membership, task), items);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CareTaskDto createTask(Long userId, Long householdId, CareTaskForm form) {
        HouseholdMember membership = accessGuard.requireActiveMember(userId, householdId);

        Pet pet = petRepository.findByIdWithHousehold(form.getPetId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hồ sơ thú cưng."));
        if (!pet.getHousehold().getId().equals(householdId)) {
            throw new AccessDeniedHouseholdException("Thú cưng không thuộc hộ gia đình hiện tại.");
        }
        if (pet.getStatus() == PetStatus.ARCHIVED) {
            throw new BusinessRuleException("Không thể tạo lịch chăm sóc cho thú cưng đang lưu trữ.");
        }

        User creator = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người dùng."));

        if (form.getAssignedToUserId() != null
                && membership.getRole() != HouseholdRole.OWNER
                && !form.getAssignedToUserId().equals(userId)) {
            throw new AccessDeniedHouseholdException("Chỉ Chủ hộ mới có quyền giao công việc cho thành viên khác.");
        }

        ResolvedTaskItems resolved = resolveItemsAndSnapshots(form);

        // Lock target HouseholdMember with PESSIMISTIC_WRITE before re-checking DB for overlapping tasks
        User assignee = lockAssigneesAndResolveTarget(householdId, null, form.getAssignedToUserId());
        int effectiveInterval = form.getRecurrenceType() == RecurrenceType.NONE ? 1 : Math.max(1, form.getRecurrenceInterval());
        LocalDate effectiveEndDate = form.getRecurrenceType() == RecurrenceType.NONE ? null : form.getEndDate();
        if (assignee != null) {
            availabilityService.assertNoAssigneeConflict(
                    householdId,
                    assignee.getId(),
                    form.getStartDate(),
                    effectiveEndDate,
                    form.getScheduledTime(),
                    resolved.totalDurationMinutes(),
                    form.getRecurrenceType(),
                    effectiveInterval,
                    null
            );
        }

        CareTask task = new CareTask();
        task.setHousehold(pet.getHousehold());
        task.setPet(pet);
        applyEditableFields(form, task, assignee, resolved);
        task.setNextOccurrenceDate(form.getStartDate());
        syncScheduledWindow(task, form.getStartDate());
        task.setStatus(CareTaskStatus.PENDING);
        task.setCreatedBy(creator);
        task.replaceItems(resolved.items());

        CareTask saved = careTaskRepository.saveAndFlush(task);
        careTaskStepService.initializeStepsForOccurrence(saved, saved.getNextOccurrenceDate());
        return CareTaskDto.from(saved, true, saved.getItems());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CareTaskDto updateTask(Long userId, Long taskId, CareTaskForm form) {
        CareTask task = findTaskOrThrow(taskId);
        HouseholdMember membership = accessGuard.requireActiveMember(userId, task.getHousehold().getId());
        requireManagePermission(membership, task);

        if (task.getStatus() != CareTaskStatus.PENDING) {
            throw new BusinessRuleException("Chỉ có thể chỉnh sửa công việc đang ở trạng thái Chờ thực hiện.");
        }

        Long householdId = task.getHousehold().getId();
        Pet pet = petRepository.findByIdWithHousehold(form.getPetId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hồ sơ thú cưng."));
        if (!pet.getHousehold().getId().equals(householdId)) {
            throw new AccessDeniedHouseholdException("Thú cưng không thuộc hộ gia đình hiện tại.");
        }
        if (pet.getStatus() == PetStatus.ARCHIVED) {
            throw new BusinessRuleException("Không thể gán lịch chăm sóc cho thú cưng đang lưu trữ.");
        }

        if (form.getAssignedToUserId() != null
                && membership.getRole() != HouseholdRole.OWNER
                && !form.getAssignedToUserId().equals(userId)) {
            throw new AccessDeniedHouseholdException("Chỉ Chủ hộ mới có quyền giao công việc cho thành viên khác.");
        }

        ResolvedTaskItems resolved = resolveItemsAndSnapshots(form);

        LocalDate candidateNextDate = (task.getNextOccurrenceDate() == null || task.getNextOccurrenceDate().isBefore(form.getStartDate()))
                ? form.getStartDate()
                : task.getNextOccurrenceDate();
        LocalDate effectiveEndDate = form.getRecurrenceType() == RecurrenceType.NONE ? null : form.getEndDate();
        if (effectiveEndDate != null && candidateNextDate.isAfter(effectiveEndDate)) {
            throw new BusinessRuleException("Ngày thực hiện kế tiếp vượt quá ngày kết thúc lặp.");
        }

        // Lock current and target HouseholdMember rows in ascending userId order to prevent circular deadlocks
        Long currentAssigneeId = task.getAssignedTo() != null ? task.getAssignedTo().getId() : null;
        User assignee = lockAssigneesAndResolveTarget(householdId, currentAssigneeId, form.getAssignedToUserId());
        int effectiveInterval = form.getRecurrenceType() == RecurrenceType.NONE ? 1 : Math.max(1, form.getRecurrenceInterval());
        if (assignee != null) {
            availabilityService.assertNoAssigneeConflict(
                    householdId,
                    assignee.getId(),
                    candidateNextDate,
                    effectiveEndDate,
                    form.getScheduledTime(),
                    resolved.totalDurationMinutes(),
                    form.getRecurrenceType(),
                    effectiveInterval,
                    task.getId()
            );
        }

        careTaskStepService.detachItemReferencesForTask(task.getId());
        task.setPet(pet);
        applyEditableFields(form, task, assignee, resolved);
        task.setNextOccurrenceDate(candidateNextDate);
        syncScheduledWindow(task, task.getNextOccurrenceDate());
        task.replaceItems(resolved.items());

        CareTask saved = careTaskRepository.saveAndFlush(task);
        careTaskStepService.syncStepsOnTaskUpdateIfUntouched(saved, saved.getNextOccurrenceDate());
        return CareTaskDto.from(saved, true, saved.getItems());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CareTaskDto assignTask(Long userId, Long taskId, Long assignedToUserId) {
        CareTask task = findTaskOrThrow(taskId);
        Long householdId = task.getHousehold().getId();
        HouseholdMember membership = accessGuard.requireActiveMember(userId, householdId);
        if (membership.getRole() != HouseholdRole.OWNER) {
            throw new AccessDeniedHouseholdException("Chỉ Chủ hộ mới có quyền phân công thành viên phụ trách.");
        }
        if (task.getStatus() != CareTaskStatus.PENDING) {
            throw new BusinessRuleException("Chỉ có thể phân công công việc đang ở trạng thái Chờ thực hiện.");
        }

        Long currentAssigneeId = task.getAssignedTo() != null ? task.getAssignedTo().getId() : null;
        User assignee = lockAssigneesAndResolveTarget(householdId, currentAssigneeId, assignedToUserId);
        if (assignee != null) {
            int effectiveDuration = task.getDurationMinutes() != null && task.getDurationMinutes() > 0
                    ? task.getDurationMinutes()
                    : DEFAULT_LEGACY_DURATION_MINUTES;
            LocalDate anchorDate = task.getNextOccurrenceDate() != null ? task.getNextOccurrenceDate() : task.getStartDate();
            availabilityService.assertNoAssigneeConflict(
                    householdId,
                    assignee.getId(),
                    anchorDate,
                    task.getEndDate(),
                    task.getScheduledTime(),
                    effectiveDuration,
                    task.getRecurrenceType(),
                    task.getRecurrenceInterval(),
                    task.getId()
            );
        }

        task.setAssignedTo(assignee);
        CareTask saved = careTaskRepository.saveAndFlush(task);
        List<CareTaskItem> items = careTaskItemRepository.findByCareTaskIdOrderBySortOrder(saved.getId());
        return CareTaskDto.from(saved, true, items);
    }

    @Transactional
    public CareLogDto completeTask(Long userId, Long taskId, LocalDate occurrenceDate, String notes) {
        return recordOccurrenceOutcome(userId, taskId, occurrenceDate, notes, CareTaskStatus.COMPLETED);
    }

    @Transactional
    public CareLogDto markMissed(Long userId, Long taskId, LocalDate occurrenceDate, String notes) {
        return recordOccurrenceOutcome(userId, taskId, occurrenceDate, notes, CareTaskStatus.MISSED);
    }

    @Transactional
    public void cancelTask(Long userId, Long taskId) {
        CareTask task = findTaskOrThrow(taskId);
        HouseholdMember membership = accessGuard.requireActiveMember(userId, task.getHousehold().getId());
        requireManagePermission(membership, task);

        if (task.getStatus() != CareTaskStatus.PENDING) {
            throw new BusinessRuleException("Không thể hủy công việc đã hoàn thành, đã bỏ lỡ hoặc đã hủy trước đó.");
        }

        task.setStatus(CareTaskStatus.CANCELLED);
        task.setNextOccurrenceDate(null);
        careTaskRepository.saveAndFlush(task);
    }

    private CareLogDto recordOccurrenceOutcome(
            Long userId,
            Long taskId,
            LocalDate requestedOccurrenceDate,
            String notes,
            CareTaskStatus outcomeStatus
    ) {
        CareTask task = findTaskOrThrow(taskId);
        accessGuard.requireActiveMember(userId, task.getHousehold().getId());

        if (task.getStatus() != CareTaskStatus.PENDING || task.getNextOccurrenceDate() == null) {
            throw new BusinessRuleException("Công việc này không còn ở trạng thái Chờ thực hiện nên không thể ghi nhận.");
        }

        LocalDate effectiveOccurrenceDate = requestedOccurrenceDate != null
                ? requestedOccurrenceDate
                : task.getNextOccurrenceDate();

        if (careLogRepository.existsByCareTaskIdAndOccurrenceDate(taskId, effectiveOccurrenceDate)) {
            throw new BusinessRuleException("Lần thực hiện ngày " + effectiveOccurrenceDate + " đã được ghi nhận trước đó.");
        }

        if (!effectiveOccurrenceDate.equals(task.getNextOccurrenceDate())) {
            throw new BusinessRuleException("Chỉ có thể ghi nhận đúng ngày thực hiện kế tiếp đang chờ (" + task.getNextOccurrenceDate() + ").");
        }

        User performer = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người dùng."));

        List<CareTaskItem> taskItems = careTaskItemRepository.findByCareTaskIdOrderBySortOrder(task.getId());
        int effectiveDuration = task.getDurationMinutes() != null && task.getDurationMinutes() > 0
                ? task.getDurationMinutes()
                : DEFAULT_LEGACY_DURATION_MINUTES;
        LocalDateTime scheduledStart = LocalDateTime.of(effectiveOccurrenceDate, task.getScheduledTime());
        Instant now = Instant.now();

        CareLog log = new CareLog();
        log.setHousehold(task.getHousehold());
        log.setCareTask(task);
        log.setPet(task.getPet());
        log.setOccurrenceDate(effectiveOccurrenceDate);
        log.setScheduledAt(scheduledStart.atZone(VN_ZONE).toInstant());
        log.setTaskTitleSnapshot(task.getTitle());
        log.setTaskTypeSnapshot(task.getTaskType());
        log.setStatus(outcomeStatus);
        log.setPerformedBy(performer);
        log.setPerformedAt(now);
        log.setNotes(notes != null && !notes.isBlank() ? notes.trim() : null);
        log.setDurationMinutesSnapshot(effectiveDuration);
        log.setActualStartAt(scheduledStart);
        log.setActualEndAt(LocalDateTime.ofInstant(now, VN_ZONE));
        log.setItemsSummarySnapshot(buildItemsSummary(taskItems, task.getTitle(), effectiveDuration));

        CareLog savedLog;
        try {
            savedLog = careLogRepository.saveAndFlush(log);
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessRuleException("Lần thực hiện này đã được ghi nhận trước đó (tránh trùng lặp).");
        }

        // Bind occurrence steps & uploaded BEFORE/AFTER photos to the newly created CareLog without auto-completing steps
        String stepsSummary = careTaskStepService.bindOccurrenceStepsToCareLog(
                task.getId(), effectiveOccurrenceDate, savedLog
        );
        if (stepsSummary != null) {
            savedLog.setStepsSummarySnapshot(stepsSummary);
            savedLog = careLogRepository.saveAndFlush(savedLog);
        }
        List<CareTaskPhoto> occurrencePhotos = careTaskPhotoRepository.findByHouseholdTaskAndOccurrence(
                task.getHousehold().getId(), task.getId(), effectiveOccurrenceDate
        );
        if (!occurrencePhotos.isEmpty()) {
            boolean dirty = false;
            for (CareTaskPhoto photo : occurrencePhotos) {
                if (photo.getCareLog() == null) {
                    photo.setCareLog(savedLog);
                    dirty = true;
                }
            }
            if (dirty) {
                careTaskPhotoRepository.saveAllAndFlush(occurrencePhotos);
            }
        }

        // Advance recurrence or close task — keeping durationMinutes & CareTaskItem snapshots untouched!
        LocalDate nextRecurringDate = null;
        if (task.getRecurrenceType().isRecurring()) {
            Optional<LocalDate> nextDate = recurrenceCalculator.calculateNextOccurrence(
                    task.getRecurrenceType(),
                    task.getRecurrenceInterval(),
                    effectiveOccurrenceDate,
                    task.getEndDate()
            );
            if (nextDate.isPresent()) {
                nextRecurringDate = nextDate.get();
                task.setNextOccurrenceDate(nextRecurringDate);
                syncScheduledWindow(task, nextRecurringDate);
                task.setStatus(CareTaskStatus.PENDING);
            } else {
                task.setNextOccurrenceDate(null);
                task.setStatus(CareTaskStatus.COMPLETED);
            }
        } else {
            task.setNextOccurrenceDate(null);
            task.setStatus(outcomeStatus);
        }

        careTaskRepository.saveAndFlush(task);
        if (nextRecurringDate != null) {
            careTaskStepService.initializeStepsForOccurrence(task, nextRecurringDate);
        }
        return CareLogDto.from(savedLog);
    }

    private record ResolvedTaskItems(
            List<CareTaskItem> items,
            int totalDurationMinutes,
            String synthesizedTitle,
            CareTaskType primaryTaskType
    ) {
    }

    private ResolvedTaskItems resolveItemsAndSnapshots(CareTaskForm form) {
        List<Long> rawCatalogIds = form.getCatalogIds();
        if (rawCatalogIds != null && !rawCatalogIds.isEmpty()) {
            Set<Long> uniqueOrderedIds = new LinkedHashSet<>();
            for (Long cid : rawCatalogIds) {
                if (cid == null || cid <= 0) {
                    throw new BusinessRuleException("Mã công việc danh mục không hợp lệ.");
                }
                uniqueOrderedIds.add(cid);
            }

            List<CareTaskItem> items = new ArrayList<>(uniqueOrderedIds.size());
            List<String> itemNames = new ArrayList<>(uniqueOrderedIds.size());
            int totalDuration = 0;
            CareTaskType primaryType = null;
            int sortOrder = 1;

            for (Long cid : uniqueOrderedIds) {
                CareTaskCatalog catalog = catalogRepository.findById(cid)
                        .orElseThrow(() -> new BusinessRuleException("Không tìm thấy công việc danh mục #" + cid + "."));

                if (catalog.getOrganization() != null) {
                    throw new BusinessRuleException(
                            "Công việc \"" + catalog.getName() + "\" thuộc danh mục riêng của tổ chức khác, không thể dùng cho Hộ gia đình."
                    );
                }
                if (catalog.getStatus() != CatalogItemStatus.ACTIVE) {
                    throw new BusinessRuleException(
                            "Công việc \"" + catalog.getName() + "\" hiện đã ngừng sử dụng."
                    );
                }
                if (catalog.getAudienceScope() != CatalogAudienceScope.HOUSEHOLD
                        && catalog.getAudienceScope() != CatalogAudienceScope.BOTH) {
                    throw new BusinessRuleException(
                            "Công việc \"" + catalog.getName() + "\" chỉ áp dụng cho Cửa hàng thú cưng (Pet Shop), không áp dụng cho Hộ gia đình."
                    );
                }
                if (catalog.getDefaultDurationMinutes() == null || catalog.getDefaultDurationMinutes() <= 0) {
                    throw new BusinessRuleException(
                            "Thời lượng mặc định của công việc \"" + catalog.getName() + "\" không hợp lệ."
                    );
                }

                CareTaskType mappedType = mapCatalogCodeToTaskType(catalog.getCode());
                if (primaryType == null) {
                    primaryType = mappedType;
                }

                CareTaskItem item = new CareTaskItem();
                item.setCatalog(catalog);
                item.setItemNameSnapshot(catalog.getName());
                item.setTaskTypeSnapshot(mappedType);
                item.setDurationMinutesSnapshot(catalog.getDefaultDurationMinutes());
                item.setSortOrder(sortOrder++);
                items.add(item);

                itemNames.add(catalog.getName());
                totalDuration += catalog.getDefaultDurationMinutes();
            }

            String synthesizedTitle = buildSynthesizedTitle(itemNames);
            return new ResolvedTaskItems(items, totalDuration, synthesizedTitle, primaryType != null ? primaryType : CareTaskType.OTHER);
        }

        // Transitional legacy path (single custom task when catalogIds is empty)
        if (form.getTitle() == null || form.getTitle().isBlank()) {
            throw new BusinessRuleException("Vui lòng chọn ít nhất một công việc chăm sóc.");
        }
        String cleanTitle = form.getTitle().trim();
        CareTaskType legacyType = form.getTaskType() != null ? form.getTaskType() : CareTaskType.OTHER;

        CareTaskItem legacyItem = new CareTaskItem();
        legacyItem.setCatalog(null);
        legacyItem.setItemNameSnapshot(cleanTitle);
        legacyItem.setTaskTypeSnapshot(legacyType);
        legacyItem.setDurationMinutesSnapshot(DEFAULT_LEGACY_DURATION_MINUTES);
        legacyItem.setSortOrder(1);

        return new ResolvedTaskItems(List.of(legacyItem), DEFAULT_LEGACY_DURATION_MINUTES, cleanTitle, legacyType);
    }

    private CareTaskType mapCatalogCodeToTaskType(String code) {
        if (code == null) {
            return CareTaskType.OTHER;
        }
        return switch (code.toUpperCase(Locale.ROOT)) {
            case "HH-FEED" -> CareTaskType.FEEDING;
            case "HH-WALK" -> CareTaskType.WALKING;
            case "SYS-BATH", "SYS-DRY" -> CareTaskType.BATHING;
            case "HH-CLEAN", "SYS-EAR", "SYS-DENTAL" -> CareTaskType.CLEANING;
            case "HH-MED" -> CareTaskType.MEDICATION_REMINDER;
            case "SYS-NAIL", "SYS-BRUSH", "SYS-GROOM" -> CareTaskType.GROOMING;
            default -> CareTaskType.OTHER;
        };
    }

    private String buildSynthesizedTitle(List<String> names) {
        String joined = String.join(", ", names);
        if (joined.length() <= MAX_TITLE_LENGTH) {
            return joined;
        }
        return joined.substring(0, MAX_TITLE_LENGTH - 3) + "...";
    }

    private String buildItemsSummary(List<CareTaskItem> items, String fallbackTitle, int fallbackDuration) {
        if (items == null || items.isEmpty()) {
            return fallbackTitle + " (" + fallbackDuration + "p)";
        }
        String joined = items.stream()
                .map(i -> i.getItemNameSnapshot() + " (" + i.getDurationMinutesSnapshot() + "p)")
                .collect(Collectors.joining(", "));
        if (joined.length() <= MAX_ITEMS_SUMMARY_LENGTH) {
            return joined;
        }
        return joined.substring(0, MAX_ITEMS_SUMMARY_LENGTH - 3) + "...";
    }

    private void syncScheduledWindow(CareTask task, LocalDate occurrenceDate) {
        if (occurrenceDate == null || task.getScheduledTime() == null) {
            return;
        }
        int mins = task.getDurationMinutes() != null && task.getDurationMinutes() > 0
                ? task.getDurationMinutes()
                : DEFAULT_LEGACY_DURATION_MINUTES;
        LocalDateTime startAt = LocalDateTime.of(occurrenceDate, task.getScheduledTime());
        task.setScheduledStartAt(startAt);
        task.setScheduledEndAt(startAt.plusMinutes(mins));
    }

    private List<CareTaskDto> toTaskDtos(List<CareTask> tasks, HouseholdMember membership) {
        if (tasks.isEmpty()) {
            return List.of();
        }
        Map<Long, List<CareTaskItem>> itemsByTaskId = loadItemsByTaskIds(tasks);
        return tasks.stream()
                .map(task -> CareTaskDto.from(
                        task,
                        canManageTask(membership, task),
                        itemsByTaskId.getOrDefault(task.getId(), List.of())
                ))
                .toList();
    }

    private Map<Long, List<CareTaskItem>> loadItemsByTaskIds(List<CareTask> tasks) {
        if (tasks == null || tasks.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = tasks.stream().map(CareTask::getId).toList();
        Map<Long, List<CareTaskItem>> byTask = new HashMap<>();
        for (CareTaskItem item : careTaskItemRepository.findByCareTaskIdIn(ids)) {
            byTask.computeIfAbsent(item.getCareTask().getId(), k -> new ArrayList<>()).add(item);
        }
        return byTask;
    }

    private boolean isDueOnOrOverdueForDay(CareTask task, LocalDate targetDate) {
        if (task.getNextOccurrenceDate() == null) {
            return false;
        }
        if (targetDate.equals(LocalDate.now()) && task.getNextOccurrenceDate().isBefore(targetDate)) {
            return true;
        }
        return recurrenceCalculator.occursOnDate(task, targetDate);
    }

    private CareTask findTaskOrThrow(Long taskId) {
        return careTaskRepository.findByIdWithDetails(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lịch chăm sóc."));
    }

    /**
     * Locks involved HouseholdMember rows with PESSIMISTIC_WRITE in ascending userId order
     * to prevent both Write Skew double-booking and circular deadlocks during reassignment.
     */
    private User lockAssigneesAndResolveTarget(Long householdId, Long currentAssigneeUserId, Long targetAssigneeUserId) {
        TreeSet<Long> orderedUserIds = new TreeSet<>();
        if (currentAssigneeUserId != null) {
            orderedUserIds.add(currentAssigneeUserId);
        }
        if (targetAssigneeUserId != null) {
            orderedUserIds.add(targetAssigneeUserId);
        }

        HouseholdMember targetMember = null;
        for (Long uid : orderedUserIds) {
            Optional<HouseholdMember> locked = householdMemberRepository.findByHouseholdIdAndUserIdForUpdate(householdId, uid);
            if (uid.equals(targetAssigneeUserId)) {
                targetMember = locked
                        .filter(m -> m.getStatus() == MemberStatus.ACTIVE)
                        .orElseThrow(() -> new BusinessRuleException(
                                "Người phụ trách phải là thành viên đang hoạt động trong hộ gia đình."
                        ));
            }
        }
        return targetMember != null ? targetMember.getUser() : null;
    }

    private boolean canManageTask(HouseholdMember membership, CareTask task) {
        return membership.getRole() == HouseholdRole.OWNER
                || task.getCreatedBy().getId().equals(membership.getUser().getId());
    }

    private void requireManagePermission(HouseholdMember membership, CareTask task) {
        if (!canManageTask(membership, task)) {
            throw new AccessDeniedHouseholdException("Bạn không có quyền chỉnh sửa hoặc hủy lịch chăm sóc của thành viên khác.");
        }
    }

    private void applyEditableFields(CareTaskForm form, CareTask task, User assignee, ResolvedTaskItems resolved) {
        task.setTitle(resolved.synthesizedTitle());
        task.setTaskType(resolved.primaryTaskType());
        task.setDurationMinutes(resolved.totalDurationMinutes());
        task.setDescription(form.getDescription() != null && !form.getDescription().isBlank()
                ? form.getDescription().trim() : null);
        task.setPriority(form.getPriority());
        task.setRecurrenceType(form.getRecurrenceType());
        int interval = form.getRecurrenceType() == RecurrenceType.NONE ? 1 : Math.max(1, form.getRecurrenceInterval());
        task.setRecurrenceInterval(interval);
        task.setStartDate(form.getStartDate());
        task.setEndDate(form.getRecurrenceType() == RecurrenceType.NONE ? null : form.getEndDate());
        task.setScheduledTime(form.getScheduledTime());
        task.setAssignedTo(assignee);
    }

    private String vietnameseDayLabel(DayOfWeek dayOfWeek) {
        return switch (dayOfWeek) {
            case MONDAY -> "Thứ 2";
            case TUESDAY -> "Thứ 3";
            case WEDNESDAY -> "Thứ 4";
            case THURSDAY -> "Thứ 5";
            case FRIDAY -> "Thứ 6";
            case SATURDAY -> "Thứ 7";
            case SUNDAY -> "Chủ nhật";
        };
    }
}
