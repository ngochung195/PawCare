package com.pawcare.care.dto;

import com.pawcare.care.entity.CareTaskStep;
import com.pawcare.care.entity.CareTaskStepStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public record CareTaskStepDto(
        Long id,
        Long careTaskId,
        Long careTaskItemId,
        Long careLogId,
        LocalDate occurrenceDate,
        int stepOrder,
        String itemNameSnapshot,
        String titleSnapshot,
        String instructionsSnapshot,
        Integer estimatedMinutesSnapshot,
        boolean requirePhotoSnapshot,
        boolean adHoc,
        CareTaskStepStatus status,
        String statusDisplayName,
        Long performedByUserId,
        String performedByName,
        Instant performedAt,
        String performedAtFormatted,
        String notes,
        boolean locked
) {
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public static CareTaskStepDto from(CareTaskStep step, boolean taskLocked) {
        boolean isLocked = taskLocked || step.getCareLog() != null;
        return new CareTaskStepDto(
                step.getId(),
                step.getCareTask().getId(),
                step.getCareTaskItem() != null ? step.getCareTaskItem().getId() : null,
                step.getCareLog() != null ? step.getCareLog().getId() : null,
                step.getOccurrenceDate(),
                step.getStepOrder(),
                step.getItemNameSnapshot(),
                step.getTitleSnapshot(),
                step.getInstructionsSnapshot(),
                step.getEstimatedMinutesSnapshot(),
                step.isRequirePhotoSnapshot(),
                step.isAdHoc(),
                step.getStatus(),
                step.getStatus().getDisplayName(),
                step.getPerformedBy() != null ? step.getPerformedBy().getId() : null,
                step.getPerformedBy() != null ? step.getPerformedBy().getFullName() : null,
                step.getPerformedAt(),
                step.getPerformedAt() != null ? step.getPerformedAt().atZone(VN_ZONE).format(DT_FMT) : null,
                step.getNotes(),
                isLocked
        );
    }
}
