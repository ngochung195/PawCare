package com.pawcare.admin.dto;

import com.pawcare.household.entity.HouseholdStatus;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public record AdminHouseholdListItemDto(
        Long id,
        String name,
        Long ownerId,
        String ownerName,
        String ownerEmail,
        long memberCount,
        long petCount,
        HouseholdStatus status,
        Instant createdAt
) {
    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.systemDefault());

    public String createdAtFormatted() {
        return createdAt == null ? "—" : DATE_TIME_FORMATTER.format(createdAt);
    }
}
