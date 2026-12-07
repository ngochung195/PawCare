package com.pawcare.care.dto;

import com.pawcare.care.entity.CareLog;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.entity.CareTaskType;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Lightweight Care Journal list entry DTO (avoids loading full steps/photos on list APIs).
 */
public record HouseholdJournalEntryDto(
        Long id,
        Long careTaskId,
        Long petId,
        String petName,
        String petAvatarUrl,
        LocalDate occurrenceDate,
        String taskTitleSnapshot,
        CareTaskType taskTypeSnapshot,
        CareTaskStatus status,
        String statusDisplayName,
        Long performedByUserId,
        String performedByName,
        Instant performedAt,
        LocalDateTime actualStartAt,
        LocalDateTime actualEndAt,
        Integer durationMinutesSnapshot,
        Long actualDurationMinutes,
        String itemsSummarySnapshot,
        String stepsSummarySnapshot,
        String notes,
        long stepCount,
        long completedStepCount,
        long skippedStepCount,
        long photoCount,
        long beforePhotoCount,
        long afterPhotoCount,
        Long coverPhotoId,
        String coverPhotoUrl
) {
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    public static HouseholdJournalEntryDto from(
            CareLog log,
            long stepCount,
            long completedStepCount,
            long skippedStepCount,
            long photoCount,
            long beforePhotoCount,
            long afterPhotoCount,
            Long coverPhotoId
    ) {
        return new HouseholdJournalEntryDto(
                log.getId(),
                log.getCareTask() != null ? log.getCareTask().getId() : null,
                log.getPet().getId(),
                log.getPet().getName(),
                log.getPet().getAvatarUrl(),
                log.getOccurrenceDate(),
                log.getTaskTitleSnapshot(),
                log.getTaskTypeSnapshot(),
                log.getStatus(),
                log.getStatus().getDisplayName(),
                log.getPerformedBy().getId(),
                log.getPerformedBy().getFullName(),
                log.getPerformedAt(),
                log.getActualStartAt(),
                log.getActualEndAt(),
                log.getDurationMinutesSnapshot(),
                computeActualDurationMinutes(log.getActualStartAt(), log.getActualEndAt()),
                log.getItemsSummarySnapshot(),
                log.getStepsSummarySnapshot(),
                log.getNotes(),
                stepCount,
                completedStepCount,
                skippedStepCount,
                photoCount,
                beforePhotoCount,
                afterPhotoCount,
                coverPhotoId,
                coverPhotoId != null ? "/care/photos/" + coverPhotoId + "/content" : null
        );
    }

    public String occurrenceDateFormatted() {
        return occurrenceDate == null ? "" : DATE_FMT.format(occurrenceDate);
    }

    public String performedAtFormatted() {
        return performedAt == null ? "" : DATETIME_FMT.format(performedAt.atZone(VN_ZONE));
    }

    public static Long computeActualDurationMinutes(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null || end.isBefore(start)) {
            return null;
        }
        return Duration.between(start, end).toMinutes();
    }
}
