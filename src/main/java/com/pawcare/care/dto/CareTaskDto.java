package com.pawcare.care.dto;

import com.pawcare.care.entity.CareTask;
import com.pawcare.care.entity.CareTaskItem;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.entity.CareTaskType;
import com.pawcare.care.entity.RecurrenceType;
import com.pawcare.care.entity.TaskPriority;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;

public record CareTaskDto(
        Long id,
        Long householdId,
        Long petId,
        String petName,
        String title,
        CareTaskType taskType,
        String description,
        TaskPriority priority,
        RecurrenceType recurrenceType,
        int recurrenceInterval,
        LocalDate startDate,
        LocalDate endDate,
        LocalDate nextOccurrenceDate,
        LocalTime scheduledTime,
        Integer durationMinutes,
        LocalDateTime scheduledStartAt,
        LocalDateTime scheduledEndAt,
        Long assignedToId,
        String assignedToName,
        CareTaskStatus status,
        Long createdById,
        String createdByName,
        boolean canManage,
        List<CareTaskItemDto> items
) {
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    public static CareTaskDto from(CareTask task, boolean canManage) {
        return from(task, canManage, List.of());
    }

    public static CareTaskDto from(CareTask task, boolean canManage, List<CareTaskItem> taskItems) {
        List<CareTaskItemDto> itemDtos = taskItems == null
                ? List.of()
                : taskItems.stream().map(CareTaskItemDto::from).toList();
        return new CareTaskDto(
                task.getId(),
                task.getHousehold().getId(),
                task.getPet().getId(),
                task.getPet().getName(),
                task.getTitle(),
                task.getTaskType(),
                task.getDescription(),
                task.getPriority(),
                task.getRecurrenceType(),
                task.getRecurrenceInterval(),
                task.getStartDate(),
                task.getEndDate(),
                task.getNextOccurrenceDate(),
                task.getScheduledTime(),
                task.getDurationMinutes(),
                task.getScheduledStartAt(),
                task.getScheduledEndAt(),
                task.getAssignedTo() != null ? task.getAssignedTo().getId() : null,
                task.getAssignedTo() != null ? task.getAssignedTo().getFullName() : null,
                task.getStatus(),
                task.getCreatedBy().getId(),
                task.getCreatedBy().getFullName(),
                canManage,
                itemDtos
        );
    }

    public CareTaskForm toForm() {
        CareTaskForm form = new CareTaskForm();
        form.setPetId(petId);
        form.setCatalogIds(items == null ? List.of()
                : items.stream().map(CareTaskItemDto::catalogId).filter(Objects::nonNull).toList());
        form.setTitle(title);
        form.setTaskType(taskType);
        form.setDescription(description);
        form.setPriority(priority);
        form.setRecurrenceType(recurrenceType);
        form.setRecurrenceInterval(recurrenceInterval);
        form.setStartDate(startDate);
        form.setEndDate(endDate);
        form.setScheduledTime(scheduledTime);
        form.setAssignedToUserId(assignedToId);
        return form;
    }

    public boolean isPending() {
        return status == CareTaskStatus.PENDING;
    }

    public boolean isOverdue() {
        return isPending() && nextOccurrenceDate != null && nextOccurrenceDate.isBefore(LocalDate.now());
    }

    public String scheduledTimeFormatted() {
        return scheduledTime == null ? "" : TIME_FMT.format(scheduledTime);
    }

    public String scheduledEndTimeFormatted() {
        return scheduledEndAt == null ? "" : TIME_FMT.format(scheduledEndAt.toLocalTime());
    }

    public String nextOccurrenceDateFormatted() {
        return nextOccurrenceDate == null ? "—" : DATE_FMT.format(nextOccurrenceDate);
    }

    public String startDateFormatted() {
        return startDate == null ? "" : DATE_FMT.format(startDate);
    }

    public String endDateFormatted() {
        return endDate == null ? null : DATE_FMT.format(endDate);
    }

    public String recurrenceLabel() {
        if (recurrenceType == RecurrenceType.NONE) {
            return "Một lần";
        }
        if (recurrenceType == RecurrenceType.CUSTOM_DAYS) {
            return "Mỗi " + recurrenceInterval + " ngày";
        }
        if (recurrenceInterval <= 1) {
            return recurrenceType.getDisplayName();
        }
        return switch (recurrenceType) {
            case DAILY -> "Mỗi " + recurrenceInterval + " ngày";
            case WEEKLY -> "Mỗi " + recurrenceInterval + " tuần";
            case MONTHLY -> "Mỗi " + recurrenceInterval + " tháng";
            default -> recurrenceType.getDisplayName();
        };
    }
}
