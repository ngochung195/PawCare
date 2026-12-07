package com.pawcare.care.dto;

import com.pawcare.care.entity.CareLog;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.entity.CareTaskType;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

public record CareLogDto(
        Long id,
        Long careTaskId,
        Long petId,
        String petName,
        LocalDate occurrenceDate,
        String taskTitleSnapshot,
        CareTaskType taskTypeSnapshot,
        CareTaskStatus status,
        String performedByName,
        Instant performedAt,
        String notes,
        Integer durationMinutesSnapshot,
        LocalDateTime actualStartAt,
        LocalDateTime actualEndAt,
        String itemsSummarySnapshot,
        String stepsSummarySnapshot,
        List<CareTaskStepDto> steps,
        List<CareTaskPhotoDto> photos
) {
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    public static CareLogDto from(CareLog log) {
        return from(log, List.of(), List.of());
    }

    public static CareLogDto from(CareLog log, List<CareTaskStepDto> steps, List<CareTaskPhotoDto> photos) {
        return new CareLogDto(
                log.getId(),
                log.getCareTask().getId(),
                log.getPet().getId(),
                log.getPet().getName(),
                log.getOccurrenceDate(),
                log.getTaskTitleSnapshot(),
                log.getTaskTypeSnapshot(),
                log.getStatus(),
                log.getPerformedBy().getFullName(),
                log.getPerformedAt(),
                log.getNotes(),
                log.getDurationMinutesSnapshot(),
                log.getActualStartAt(),
                log.getActualEndAt(),
                log.getItemsSummarySnapshot(),
                log.getStepsSummarySnapshot(),
                steps != null ? steps : List.of(),
                photos != null ? photos : List.of()
        );
    }

    public String occurrenceDateFormatted() {
        return occurrenceDate == null ? "" : DATE_FMT.format(occurrenceDate);
    }

    public String performedAtFormatted() {
        return performedAt == null ? "" : DATETIME_FMT.format(performedAt.atZone(VN_ZONE));
    }
}
