package com.pawcare.health.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

public record HealthTimelineItemDto(
        String itemKind, // "RECORD" or "VACCINATION"
        Long id,
        String categoryLabel,
        String badgeVariant, // "primary", "danger", "warning", "success"
        String title,
        String summary,
        String sourceLabel,
        LocalDate eventDate,
        LocalDate nextDate,
        String nextDateLabel,
        String recordedByName,
        Instant recordedAt
) {
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public String eventDateFormatted() {
        return eventDate == null ? "" : DATE_FMT.format(eventDate);
    }

    public String nextDateFormatted() {
        return nextDate == null ? null : DATE_FMT.format(nextDate);
    }

    public boolean isRecord() {
        return "RECORD".equals(itemKind);
    }
}
