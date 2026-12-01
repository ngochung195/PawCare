package com.pawcare.care.service;

import com.pawcare.care.dto.CareLogDto;
import com.pawcare.care.dto.CareTaskDto;
import com.pawcare.care.dto.CareTaskForm;
import com.pawcare.care.dto.WeeklyDayScheduleDto;
import com.pawcare.care.entity.CareLog;
import com.pawcare.care.entity.CareTask;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.entity.CareTaskType;
import com.pawcare.care.entity.RecurrenceType;
import com.pawcare.care.repository.CareLogRepository;
import com.pawcare.care.repository.CareTaskRepository;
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
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class CareTaskService {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final CareTaskRepository careTaskRepository;
    private final CareLogRepository careLogRepository;
    private final PetRepository petRepository;
    private final UserRepository userRepository;
    private final HouseholdMemberRepository householdMemberRepository;
    private final HouseholdAccessGuard accessGuard;
    private final RecurrenceCalculator recurrenceCalculator;

    public CareTaskService(
            CareTaskRepository careTaskRepository,
            CareLogRepository careLogRepository,
            PetRepository petRepository,
            UserRepository userRepository,
            HouseholdMemberRepository householdMemberRepository,
            HouseholdAccessGuard accessGuard,
            RecurrenceCalculator recurrenceCalculator
    ) {
        this.careTaskRepository = careTaskRepository;
        this.careLogRepository = careLogRepository;
        this.petRepository = petRepository;
        this.userRepository = userRepository;
        this.householdMemberRepository = householdMemberRepository;
        this.accessGuard = accessGuard;
        this.recurrenceCalculator = recurrenceCalculator;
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
        return careTaskRepository.searchTasks(householdId, petId, status, taskType, assignedToId)
                .stream()
                .map(task -> CareTaskDto.from(task, canManageTask(membership, task)))
                .toList();
    }

    public List<CareTaskDto> getDailyTasks(Long userId, Long householdId, LocalDate date, Long petId) {
        HouseholdMember membership = accessGuard.requireMemberAllowLocked(userId, householdId);
        LocalDate effectiveDate = date == null ? LocalDate.now() : date;

        List<CareTask> candidates = careTaskRepository.findPendingTasksUpToDate(householdId, effectiveDate, petId);
        return candidates.stream()
                .filter(task -> isDueOnOrOverdueForDay(task, effectiveDate))
                .map(task -> CareTaskDto.from(task, canManageTask(membership, task)))
                .toList();
    }

    public List<WeeklyDayScheduleDto> getWeeklySchedule(Long userId, Long householdId, LocalDate weekAnchor, Long petId) {
        HouseholdMember membership = accessGuard.requireMemberAllowLocked(userId, householdId);
        LocalDate anchor = weekAnchor == null ? LocalDate.now() : weekAnchor;
        LocalDate monday = anchor.with(DayOfWeek.MONDAY);
        LocalDate sunday = monday.plusDays(6);
        LocalDate today = LocalDate.now();

        List<CareTask> candidates = careTaskRepository.findPendingTasksUpToDate(householdId, sunday, petId);
        List<WeeklyDayScheduleDto> days = new ArrayList<>(7);
        for (int i = 0; i < 7; i++) {
            LocalDate currentDay = monday.plusDays(i);
            List<CareTaskDto> dayTasks = candidates.stream()
                    .filter(task -> recurrenceCalculator.occursOnDate(task, currentDay))
                    .map(task -> CareTaskDto.from(task, canManageTask(membership, task)))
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
        return CareTaskDto.from(task, canManageTask(membership, task));
    }

    @Transactional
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

        User assignee = resolveAssignee(householdId, form.getAssignedToUserId());
        // Non-owner members may only assign tasks to themselves or leave unassigned
        if (assignee != null
                && membership.getRole() != HouseholdRole.OWNER
                && !assignee.getId().equals(userId)) {
            throw new AccessDeniedHouseholdException("Chỉ Chủ hộ mới có quyền giao công việc cho thành viên khác.");
        }

        CareTask task = new CareTask();
        task.setHousehold(pet.getHousehold());
        task.setPet(pet);
        applyEditableFields(form, task, assignee);
        task.setNextOccurrenceDate(form.getStartDate());
        task.setStatus(CareTaskStatus.PENDING);
        task.setCreatedBy(creator);

        CareTask saved = careTaskRepository.save(task);
        return CareTaskDto.from(saved, true);
    }

    @Transactional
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

        User assignee = resolveAssignee(householdId, form.getAssignedToUserId());
        if (assignee != null
                && membership.getRole() != HouseholdRole.OWNER
                && !assignee.getId().equals(userId)) {
            throw new AccessDeniedHouseholdException("Chỉ Chủ hộ mới có quyền giao công việc cho thành viên khác.");
        }

        task.setPet(pet);
        applyEditableFields(form, task, assignee);
        // Keep nextOccurrenceDate aligned if startDate moved forward
        if (task.getNextOccurrenceDate() == null || task.getNextOccurrenceDate().isBefore(form.getStartDate())) {
            task.setNextOccurrenceDate(form.getStartDate());
        }
        if (task.getEndDate() != null && task.getNextOccurrenceDate().isAfter(task.getEndDate())) {
            throw new BusinessRuleException("Ngày thực hiện kế tiếp vượt quá ngày kết thúc lặp.");
        }

        CareTask saved = careTaskRepository.save(task);
        return CareTaskDto.from(saved, true);
    }

    @Transactional
    public CareTaskDto assignTask(Long userId, Long taskId, Long assignedToUserId) {
        CareTask task = findTaskOrThrow(taskId);
        HouseholdMember membership = accessGuard.requireActiveMember(userId, task.getHousehold().getId());
        if (membership.getRole() != HouseholdRole.OWNER) {
            throw new AccessDeniedHouseholdException("Chỉ Chủ hộ mới có quyền phân công thành viên phụ trách.");
        }
        if (task.getStatus() != CareTaskStatus.PENDING) {
            throw new BusinessRuleException("Chỉ có thể phân công công việc đang ở trạng thái Chờ thực hiện.");
        }

        User assignee = resolveAssignee(task.getHousehold().getId(), assignedToUserId);
        task.setAssignedTo(assignee);
        CareTask saved = careTaskRepository.save(task);
        return CareTaskDto.from(saved, true);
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
        careTaskRepository.save(task);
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

        CareLog log = new CareLog();
        log.setHousehold(task.getHousehold());
        log.setCareTask(task);
        log.setPet(task.getPet());
        log.setOccurrenceDate(effectiveOccurrenceDate);
        log.setScheduledAt(LocalDateTime.of(effectiveOccurrenceDate, task.getScheduledTime()).atZone(VN_ZONE).toInstant());
        log.setTaskTitleSnapshot(task.getTitle());
        log.setTaskTypeSnapshot(task.getTaskType());
        log.setStatus(outcomeStatus);
        log.setPerformedBy(performer);
        log.setPerformedAt(Instant.now());
        log.setNotes(notes != null && !notes.isBlank() ? notes.trim() : null);

        CareLog savedLog;
        try {
            savedLog = careLogRepository.saveAndFlush(log);
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessRuleException("Lần thực hiện này đã được ghi nhận trước đó (tránh trùng lặp).");
        }

        // Advance recurrence or close task
        if (task.getRecurrenceType().isRecurring()) {
            Optional<LocalDate> nextDate = recurrenceCalculator.calculateNextOccurrence(
                    task.getRecurrenceType(),
                    task.getRecurrenceInterval(),
                    effectiveOccurrenceDate,
                    task.getEndDate()
            );
            if (nextDate.isPresent()) {
                task.setNextOccurrenceDate(nextDate.get());
                task.setStatus(CareTaskStatus.PENDING);
            } else {
                task.setNextOccurrenceDate(null);
                task.setStatus(CareTaskStatus.COMPLETED);
            }
        } else {
            task.setNextOccurrenceDate(null);
            task.setStatus(outcomeStatus);
        }

        careTaskRepository.save(task);
        return CareLogDto.from(savedLog);
    }

    private boolean isDueOnOrOverdueForDay(CareTask task, LocalDate targetDate) {
        if (task.getNextOccurrenceDate() == null) {
            return false;
        }
        // Include overdue tasks when viewing today, plus tasks scheduled on targetDate
        if (targetDate.equals(LocalDate.now()) && task.getNextOccurrenceDate().isBefore(targetDate)) {
            return true;
        }
        return recurrenceCalculator.occursOnDate(task, targetDate);
    }

    private CareTask findTaskOrThrow(Long taskId) {
        return careTaskRepository.findByIdWithDetails(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lịch chăm sóc."));
    }

    private User resolveAssignee(Long householdId, Long assignedToUserId) {
        if (assignedToUserId == null) {
            return null;
        }
        HouseholdMember member = householdMemberRepository
                .findActiveMembership(householdId, assignedToUserId, MemberStatus.ACTIVE)
                .orElseThrow(() -> new BusinessRuleException("Người phụ trách phải là thành viên đang hoạt động trong hộ gia đình."));
        return member.getUser();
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

    private void applyEditableFields(CareTaskForm form, CareTask task, User assignee) {
        task.setTitle(form.getTitle().trim());
        task.setTaskType(form.getTaskType());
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
