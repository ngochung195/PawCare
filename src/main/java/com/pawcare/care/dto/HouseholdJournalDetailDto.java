package com.pawcare.care.dto;

import com.pawcare.care.entity.CareLog;
import com.pawcare.care.entity.CareTaskPhotoType;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.entity.CareTaskType;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Full Care Journal detail DTO combining immutable CareLog snapshots,
 * CareTaskItem snapshots, CareTaskStep snapshots, and grouped protected photos.
 */
public record HouseholdJournalDetailDto(
        Long id,
        Long householdId,
        Long careTaskId,
        Long petId,
        String petName,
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
        List<CareTaskItemDto> items,
        List<CareTaskStepDto> steps,
        List<CareTaskPhotoDto> beforePhotos,
        List<CareTaskPhotoDto> afterPhotos,
        List<CareTaskPhotoDto> otherPhotos
) {
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    public static HouseholdJournalDetailDto from(
            CareLog log,
            List<CareTaskItemDto> items,
            List<CareTaskStepDto> steps,
            List<CareTaskPhotoDto> allPhotos
    ) {
        List<CareTaskPhotoDto> safePhotos = allPhotos != null ? allPhotos : List.of();
        List<CareTaskPhotoDto> before = safePhotos.stream()
                .filter(p -> p.imageType() == CareTaskPhotoType.BEFORE)
                .toList();
        List<CareTaskPhotoDto> after = safePhotos.stream()
                .filter(p -> p.imageType() == CareTaskPhotoType.AFTER)
                .toList();
        List<CareTaskPhotoDto> other = safePhotos.stream()
                .filter(p -> p.imageType() == CareTaskPhotoType.OTHER)
                .toList();

        return new HouseholdJournalDetailDto(
                log.getId(),
                log.getHousehold().getId(),
                log.getCareTask() != null ? log.getCareTask().getId() : null,
                log.getPet().getId(),
                log.getPet().getName(),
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
                HouseholdJournalEntryDto.computeActualDurationMinutes(log.getActualStartAt(), log.getActualEndAt()),
                log.getItemsSummarySnapshot(),
                log.getStepsSummarySnapshot(),
                log.getNotes(),
                items != null ? items : List.of(),
                steps != null ? steps : List.of(),
                before,
                after,
                other
        );
    }

    public String occurrenceDateFormatted() {
        return occurrenceDate == null ? "" : DATE_FMT.format(occurrenceDate);
    }

    public String performedAtFormatted() {
        return performedAt == null ? "" : DATETIME_FMT.format(performedAt.atZone(VN_ZONE));
    }

    public String actualWindowFormatted() {
        if (actualStartAt == null && actualEndAt == null) {
            return null;
        }
        String start = actualStartAt != null ? TIME_FMT.format(actualStartAt) : "--:--";
        String end = actualEndAt != null ? TIME_FMT.format(actualEndAt) : "--:--";
        return start + " → " + end;
    }

    public int totalPhotos() {
        return beforePhotos.size() + afterPhotos.size() + otherPhotos.size();
    }
}
