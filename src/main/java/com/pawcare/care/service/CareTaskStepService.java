package com.pawcare.care.service;

import com.pawcare.care.dto.CareTaskChecklistResponse;
import com.pawcare.care.dto.CareTaskStepDto;
import com.pawcare.care.entity.CareLog;
import com.pawcare.care.entity.CareTask;
import com.pawcare.care.entity.CareTaskItem;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.entity.CareTaskStep;
import com.pawcare.care.entity.CareTaskStepStatus;
import com.pawcare.care.repository.CareTaskRepository;
import com.pawcare.care.repository.CareTaskStepRepository;
import com.pawcare.catalog.entity.CareTaskStepTemplate;
import com.pawcare.catalog.repository.CareTaskStepTemplateRepository;
import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.security.HouseholdAccessGuard;
import com.pawcare.user.entity.User;
import com.pawcare.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class CareTaskStepService {

    private static final int MAX_TITLE_LENGTH = 150;
    private static final int MAX_INSTRUCTIONS_LENGTH = 1000;
    private static final int MAX_NOTES_LENGTH = 1000;

    private final CareTaskStepRepository stepRepository;
    private final CareTaskRepository careTaskRepository;
    private final CareTaskStepTemplateRepository stepTemplateRepository;
    private final UserRepository userRepository;
    private final HouseholdAccessGuard accessGuard;

    public CareTaskStepService(
            CareTaskStepRepository stepRepository,
            CareTaskRepository careTaskRepository,
            CareTaskStepTemplateRepository stepTemplateRepository,
            UserRepository userRepository,
            HouseholdAccessGuard accessGuard
    ) {
        this.stepRepository = stepRepository;
        this.careTaskRepository = careTaskRepository;
        this.stepTemplateRepository = stepTemplateRepository;
        this.userRepository = userRepository;
        this.accessGuard = accessGuard;
    }

    /**
     * Snapshots default steps from care_task_step_templates into care_task_steps for a specific occurrence.
     * Idempotent: never duplicates steps if the occurrence already has steps.
     */
    @Transactional
    public List<CareTaskStep> initializeStepsForOccurrence(CareTask task, LocalDate occurrenceDate) {
        if (task == null || task.getId() == null || occurrenceDate == null) {
            return List.of();
        }
        if (stepRepository.existsByCareTaskIdAndOccurrenceDate(task.getId(), occurrenceDate)) {
            return stepRepository.findByTaskAndOccurrenceDate(task.getId(), occurrenceDate);
        }

        List<CareTaskItem> items = task.getItems();
        if (items == null || items.isEmpty()) {
            return List.of();
        }

        Set<Long> catalogIds = new LinkedHashSet<>();
        for (CareTaskItem item : items) {
            if (item.getCatalog() != null && item.getCatalog().getId() != null) {
                catalogIds.add(item.getCatalog().getId());
            }
        }
        if (catalogIds.isEmpty()) {
            return List.of();
        }

        Map<Long, List<CareTaskStepTemplate>> templatesByCatalogId = new HashMap<>();
        for (CareTaskStepTemplate template : stepTemplateRepository
                .findByCatalogIdInOrderByCatalogIdAscStepOrderAscIdAsc(catalogIds)) {
            templatesByCatalogId
                    .computeIfAbsent(template.getCatalog().getId(), k -> new ArrayList<>())
                    .add(template);
        }

        List<CareTaskStep> created = new ArrayList<>();
        int stepOrder = 1;
        for (CareTaskItem item : items) {
            if (item.getCatalog() == null || item.getCatalog().getId() == null) {
                continue;
            }
            List<CareTaskStepTemplate> templates = templatesByCatalogId.getOrDefault(item.getCatalog().getId(), List.of());
            for (CareTaskStepTemplate tpl : templates) {
                CareTaskStep step = new CareTaskStep();
                step.setHousehold(task.getHousehold());
                step.setCareTask(task);
                step.setCareTaskItem(item);
                step.setOccurrenceDate(occurrenceDate);
                step.setStepOrder(stepOrder++);
                step.setItemNameSnapshot(item.getItemNameSnapshot());
                step.setTitleSnapshot(tpl.getTitle());
                step.setInstructionsSnapshot(tpl.getInstructions());
                step.setEstimatedMinutesSnapshot(tpl.getEstimatedMinutes());
                step.setRequirePhotoSnapshot(tpl.isRequirePhoto());
                step.setAdHoc(false);
                step.setStatus(CareTaskStepStatus.PENDING);
                created.add(step);
            }
        }

        if (created.isEmpty()) {
            return List.of();
        }
        return stepRepository.saveAllAndFlush(created);
    }

    /**
     * Detaches CareTaskItem references on existing steps before CareTask.replaceItems()
     * removes old items, keeping Hibernate's persistence context consistent with ON DELETE SET NULL.
     */
    @Transactional
    public void detachItemReferencesForTask(Long careTaskId) {
        if (careTaskId == null) {
            return;
        }
        List<CareTaskStep> allSteps = stepRepository.findByCareTaskId(careTaskId);
        boolean dirty = false;
        for (CareTaskStep step : allSteps) {
            if (step.getCareTaskItem() != null) {
                step.setCareTaskItem(null);
                dirty = true;
            }
        }
        if (dirty) {
            stepRepository.saveAllAndFlush(allSteps);
        }
    }

    /**
     * Safely synchronizes default steps when a PENDING CareTask is edited:
     * only replaces untouched PENDING steps if no step in the active occurrence has been executed yet.
     */
    @Transactional
    public void syncStepsOnTaskUpdateIfUntouched(CareTask task, LocalDate occurrenceDate) {
        if (task == null || task.getId() == null || occurrenceDate == null) {
            return;
        }
        List<CareTaskStep> existing = stepRepository.findByTaskAndOccurrenceDate(task.getId(), occurrenceDate);
        if (existing.isEmpty()) {
            initializeStepsForOccurrence(task, occurrenceDate);
            return;
        }
        boolean anyExecutedOrAdHoc = existing.stream()
                .anyMatch(s -> s.getCareLog() != null || s.getStatus() != CareTaskStepStatus.PENDING || s.isAdHoc());
        if (anyExecutedOrAdHoc) {
            // Preserve user's in-progress execution and ad-hoc steps without duplicating
            return;
        }
        stepRepository.deleteByCareTaskIdAndOccurrenceDateAndCareLogIsNull(task.getId(), occurrenceDate);
        stepRepository.flush();
        initializeStepsForOccurrence(task, occurrenceDate);
    }

    /**
     * Binds all steps of the given occurrence to the newly created CareLog (freezing history)
     * WITHOUT auto-completing any PENDING steps, and returns a human-readable summary snapshot.
     */
    @Transactional
    public String bindOccurrenceStepsToCareLog(Long careTaskId, LocalDate occurrenceDate, CareLog careLog) {
        if (careTaskId == null || occurrenceDate == null || careLog == null) {
            return null;
        }
        List<CareTaskStep> steps = stepRepository.findByTaskAndOccurrenceDate(careTaskId, occurrenceDate);
        if (steps.isEmpty()) {
            return null;
        }

        int completed = 0;
        int skipped = 0;
        int pending = 0;
        for (CareTaskStep step : steps) {
            if (step.getCareLog() == null) {
                step.setCareLog(careLog);
            }
            switch (step.getStatus()) {
                case COMPLETED -> completed++;
                case SKIPPED -> skipped++;
                case PENDING -> pending++;
            }
        }
        stepRepository.saveAllAndFlush(steps);

        StringBuilder sb = new StringBuilder();
        sb.append("Hoàn thành ").append(completed).append("/").append(steps.size()).append(" bước");
        if (skipped > 0) {
            sb.append(", bỏ qua ").append(skipped).append(" bước");
        }
        if (pending > 0) {
            sb.append(", chưa tick ").append(pending).append(" bước");
        }
        return sb.toString();
    }

    public CareTaskChecklistResponse getChecklist(Long actorUserId, Long householdId, Long taskId) {
        accessGuard.requireMemberAllowLocked(actorUserId, householdId);
        CareTask task = requireTaskInHousehold(taskId, householdId);

        LocalDate activeDate = resolveDisplayOccurrenceDate(task);
        List<CareTaskStep> steps = activeDate != null
                ? stepRepository.findByTaskAndOccurrenceDate(task.getId(), activeDate)
                : List.of();
        boolean taskLocked = task.getStatus() != CareTaskStatus.PENDING;
        return toChecklistResponse(task.getId(), activeDate, steps, taskLocked);
    }

    @Transactional
    public CareTaskStepDto addAdHocStep(
            Long actorUserId,
            Long householdId,
            Long taskId,
            String title,
            String instructions,
            Integer estimatedMinutes,
            boolean requirePhoto
    ) {
        accessGuard.requireActiveMember(actorUserId, householdId);
        CareTask task = requireTaskInHousehold(taskId, householdId);
        requirePendingTask(task);

        String cleanTitle = validateTitle(title);
        String cleanInstructions = validateInstructions(instructions);
        if (estimatedMinutes != null && estimatedMinutes < 0) {
            throw new BusinessRuleException("Thời lượng ước tính của bước không được âm.");
        }

        LocalDate occDate = task.getNextOccurrenceDate();
        List<CareTaskStep> existing = stepRepository.findByTaskAndOccurrenceDate(task.getId(), occDate);
        int nextOrder = existing.stream()
                .mapToInt(CareTaskStep::getStepOrder)
                .max()
                .orElse(0) + 1;

        CareTaskStep step = new CareTaskStep();
        step.setHousehold(task.getHousehold());
        step.setCareTask(task);
        step.setOccurrenceDate(occDate);
        step.setStepOrder(nextOrder);
        step.setItemNameSnapshot("Bước phát sinh");
        step.setTitleSnapshot(cleanTitle);
        step.setInstructionsSnapshot(cleanInstructions);
        step.setEstimatedMinutesSnapshot(estimatedMinutes);
        step.setRequirePhotoSnapshot(requirePhoto);
        step.setAdHoc(true);
        step.setStatus(CareTaskStepStatus.PENDING);

        CareTaskStep saved = stepRepository.saveAndFlush(step);
        return CareTaskStepDto.from(saved, false);
    }

    @Transactional
    public CareTaskStepDto updateStepContent(
            Long actorUserId,
            Long householdId,
            Long taskId,
            Long stepId,
            String title,
            String instructions,
            String notes
    ) {
        HouseholdMember membership = accessGuard.requireActiveMember(actorUserId, householdId);
        CareTaskStep step = requireStepInTaskAndHousehold(stepId, taskId, householdId);
        CareTask task = step.getCareTask();
        requirePendingTask(task);
        requireEditableStep(step);
        requireStepEditPermission(membership, task, step);

        if (title != null) {
            step.setTitleSnapshot(validateTitle(title));
        }
        if (instructions != null) {
            step.setInstructionsSnapshot(validateInstructions(instructions));
        }
        if (notes != null) {
            step.setNotes(validateNotes(notes));
        }

        CareTaskStep saved = stepRepository.saveAndFlush(step);
        return CareTaskStepDto.from(saved, false);
    }

    @Transactional
    public CareTaskChecklistResponse reorderSteps(
            Long actorUserId,
            Long householdId,
            Long taskId,
            List<Long> orderedStepIds
    ) {
        HouseholdMember membership = accessGuard.requireActiveMember(actorUserId, householdId);
        CareTask task = requireTaskInHousehold(taskId, householdId);
        requirePendingTask(task);
        if (!canManageOrExecuteTask(membership, task)) {
            throw new AccessDeniedHouseholdException("Bạn không có quyền sắp xếp lại thứ tự các bước của lịch này.");
        }

        LocalDate occDate = task.getNextOccurrenceDate();
        List<CareTaskStep> current = stepRepository.findByTaskAndOccurrenceDate(task.getId(), occDate);
        if (orderedStepIds == null || orderedStepIds.size() != current.size()) {
            throw new BusinessRuleException("Danh sách thứ tự bước không khớp với số bước hiện có.");
        }

        Map<Long, CareTaskStep> byId = new HashMap<>();
        for (CareTaskStep s : current) {
            if (s.getCareLog() != null) {
                throw new BusinessRuleException("Không thể thay đổi thứ tự các bước đã khóa vào nhật ký.");
            }
            byId.put(s.getId(), s);
        }

        List<CareTaskStep> reordered = new ArrayList<>(current.size());
        int order = 1;
        for (Long id : orderedStepIds) {
            CareTaskStep step = byId.remove(id);
            if (step == null) {
                throw new BusinessRuleException("Danh sách thứ tự chứa mã bước không hợp lệ hoặc bị trùng lặp.");
            }
            step.setStepOrder(order++);
            reordered.add(step);
        }

        stepRepository.saveAllAndFlush(reordered);
        return toChecklistResponse(task.getId(), occDate, reordered, false);
    }

    @Transactional
    public CareTaskStepDto completeStep(
            Long actorUserId,
            Long householdId,
            Long taskId,
            Long stepId,
            String notes
    ) {
        return transitionStepStatus(actorUserId, householdId, taskId, stepId, CareTaskStepStatus.COMPLETED, notes);
    }

    @Transactional
    public CareTaskStepDto skipStep(
            Long actorUserId,
            Long householdId,
            Long taskId,
            Long stepId,
            String notes
    ) {
        return transitionStepStatus(actorUserId, householdId, taskId, stepId, CareTaskStepStatus.SKIPPED, notes);
    }

    @Transactional
    public CareTaskStepDto reopenStep(
            Long actorUserId,
            Long householdId,
            Long taskId,
            Long stepId
    ) {
        HouseholdMember membership = accessGuard.requireActiveMember(actorUserId, householdId);
        CareTaskStep step = requireStepInTaskAndHousehold(stepId, taskId, householdId);
        CareTask task = step.getCareTask();
        requirePendingTask(task);
        if (step.getCareLog() != null) {
            throw new BusinessRuleException("Bước này đã thuộc nhật ký hoàn thành, không thể mở lại.");
        }
        if (step.getStatus() == CareTaskStepStatus.PENDING) {
            return CareTaskStepDto.from(step, false);
        }

        boolean isPerformer = step.getPerformedBy() != null && step.getPerformedBy().getId().equals(actorUserId);
        boolean canReopen = membership.getRole() == HouseholdRole.OWNER
                || task.getCreatedBy().getId().equals(actorUserId)
                || isPerformer;
        if (!canReopen) {
            throw new AccessDeniedHouseholdException(
                    "Chỉ Chủ hộ, người tạo lịch hoặc người đã thực hiện bước này mới có quyền mở lại."
            );
        }

        step.setStatus(CareTaskStepStatus.PENDING);
        step.setPerformedBy(null);
        step.setPerformedAt(null);
        CareTaskStep saved = stepRepository.saveAndFlush(step);
        return CareTaskStepDto.from(saved, false);
    }

    private CareTaskStepDto transitionStepStatus(
            Long actorUserId,
            Long householdId,
            Long taskId,
            Long stepId,
            CareTaskStepStatus targetStatus,
            String notes
    ) {
        accessGuard.requireActiveMember(actorUserId, householdId);
        CareTaskStep step = requireStepInTaskAndHousehold(stepId, taskId, householdId);
        CareTask task = step.getCareTask();
        requirePendingTask(task);

        if (step.getCareLog() != null) {
            throw new BusinessRuleException("Lượt chăm sóc này đã được ghi nhận vào nhật ký, không thể thay đổi trạng thái bước.");
        }
        if (step.getStatus() == CareTaskStepStatus.COMPLETED) {
            throw new BusinessRuleException("Bước này đã được đánh dấu hoàn thành trước đó.");
        }
        if (step.getStatus() == CareTaskStepStatus.SKIPPED) {
            throw new BusinessRuleException("Bước này đã được đánh dấu bỏ qua trước đó.");
        }

        User performer = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người dùng."));

        step.setStatus(targetStatus);
        step.setPerformedBy(performer);
        step.setPerformedAt(Instant.now());
        if (notes != null) {
            step.setNotes(validateNotes(notes));
        }

        CareTaskStep saved = stepRepository.saveAndFlush(step);
        return CareTaskStepDto.from(saved, false);
    }

    private CareTask requireTaskInHousehold(Long taskId, Long householdId) {
        CareTask task = careTaskRepository.findByIdWithDetails(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lịch chăm sóc."));
        if (!task.getHousehold().getId().equals(householdId)) {
            throw new AccessDeniedHouseholdException("Lịch chăm sóc không thuộc hộ gia đình hiện tại.");
        }
        return task;
    }

    private CareTaskStep requireStepInTaskAndHousehold(Long stepId, Long taskId, Long householdId) {
        CareTaskStep step = stepRepository.findByIdAndHouseholdId(stepId, householdId)
                .orElseThrow(() -> new AccessDeniedHouseholdException("Không tìm thấy bước thực hiện thuộc hộ gia đình hiện tại."));
        if (!step.getCareTask().getId().equals(taskId)) {
            throw new BusinessRuleException("Bước thực hiện không thuộc lịch chăm sóc đang thao tác.");
        }
        return step;
    }

    private void requirePendingTask(CareTask task) {
        if (task.getStatus() != CareTaskStatus.PENDING || task.getNextOccurrenceDate() == null) {
            throw new BusinessRuleException("Chỉ có thể thao tác checklist trên lịch chăm sóc đang Chờ thực hiện.");
        }
    }

    private void requireEditableStep(CareTaskStep step) {
        if (step.getCareLog() != null || step.getStatus() != CareTaskStepStatus.PENDING) {
            throw new BusinessRuleException(
                    "Không thể chỉnh sửa nội dung bước đã hoàn thành, đã bỏ qua hoặc đã khóa vào nhật ký để bảo toàn lịch sử."
            );
        }
    }

    private void requireStepEditPermission(HouseholdMember membership, CareTask task, CareTaskStep step) {
        if (!canManageOrExecuteTask(membership, task) && !step.isAdHoc()) {
            throw new AccessDeniedHouseholdException("Bạn không có quyền chỉnh sửa nội dung bước của lịch chăm sóc này.");
        }
    }

    private boolean canManageOrExecuteTask(HouseholdMember membership, CareTask task) {
        Long uid = membership.getUser().getId();
        return membership.getRole() == HouseholdRole.OWNER
                || (task.getCreatedBy() != null && task.getCreatedBy().getId().equals(uid))
                || (task.getAssignedTo() != null && task.getAssignedTo().getId().equals(uid));
    }

    private LocalDate resolveDisplayOccurrenceDate(CareTask task) {
        if (task.getNextOccurrenceDate() != null) {
            return task.getNextOccurrenceDate();
        }
        return task.getStartDate();
    }

    private CareTaskChecklistResponse toChecklistResponse(
            Long taskId,
            LocalDate occDate,
            List<CareTaskStep> steps,
            boolean taskLocked
    ) {
        int completed = 0;
        int skipped = 0;
        int pending = 0;
        List<CareTaskStepDto> dtos = new ArrayList<>(steps.size());
        for (CareTaskStep s : steps) {
            switch (s.getStatus()) {
                case COMPLETED -> completed++;
                case SKIPPED -> skipped++;
                case PENDING -> pending++;
            }
            dtos.add(CareTaskStepDto.from(s, taskLocked));
        }
        return new CareTaskChecklistResponse(taskId, occDate, steps.size(), completed, skipped, pending, taskLocked, dtos);
    }

    private String validateTitle(String title) {
        if (title == null || title.isBlank()) {
            throw new BusinessRuleException("Vui lòng nhập tiêu đề bước thực hiện.");
        }
        String trimmed = title.trim();
        if (trimmed.length() > MAX_TITLE_LENGTH) {
            throw new BusinessRuleException("Tiêu đề bước không được vượt quá " + MAX_TITLE_LENGTH + " ký tự.");
        }
        return trimmed;
    }

    private String validateInstructions(String instructions) {
        if (instructions == null || instructions.isBlank()) {
            return null;
        }
        String trimmed = instructions.trim();
        if (trimmed.length() > MAX_INSTRUCTIONS_LENGTH) {
            throw new BusinessRuleException("Hướng dẫn bước không được vượt quá " + MAX_INSTRUCTIONS_LENGTH + " ký tự.");
        }
        return trimmed;
    }

    private String validateNotes(String notes) {
        if (notes == null || notes.isBlank()) {
            return null;
        }
        String trimmed = notes.trim();
        if (trimmed.length() > MAX_NOTES_LENGTH) {
            throw new BusinessRuleException("Ghi chú bước không được vượt quá " + MAX_NOTES_LENGTH + " ký tự.");
        }
        return trimmed;
    }
}
