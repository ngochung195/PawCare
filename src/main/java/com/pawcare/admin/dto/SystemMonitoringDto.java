package com.pawcare.admin.dto;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public record SystemMonitoringDto(
        String applicationStatus,
        String applicationName,
        String applicationVersion,
        String activeProfiles,
        Instant startedAt,
        String uptimeFormatted,
        boolean databaseUp,
        String databaseProduct,
        long databaseLatencyMs,
        String javaVersion,
        int availableProcessors,
        long heapUsedMb,
        long heapMaxMb,
        int heapUsagePercent,
        long totalAuditLogs,
        Instant checkedAt
) {
    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss").withZone(ZoneId.systemDefault());

    public String startedAtFormatted() {
        return startedAt == null ? "—" : DATE_TIME_FORMATTER.format(startedAt);
    }

    public String checkedAtFormatted() {
        return checkedAt == null ? "—" : DATE_TIME_FORMATTER.format(checkedAt);
    }
}
