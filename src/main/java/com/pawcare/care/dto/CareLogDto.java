package com.pawcare.care.dto;

import com.pawcare.care.entity.CareLog;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.entity.CareTaskType;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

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
        String notes
) {
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    public static CareLogDto from(CareLog log) {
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
                log.getNotes()
        );
    }

    public String occurrenceDateFormatted() {
        return occurrenceDate == null ? "" : DATE_FMT.format(occurrenceDate);
    }

    public String performedAtFormatted() {
        return performedAt == null ? "" : DATETIME_FMT.format(performedAt.atZone(VN_ZONE));
    }
}
