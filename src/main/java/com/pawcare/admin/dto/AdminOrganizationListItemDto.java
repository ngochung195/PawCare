package com.pawcare.admin.dto;

import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.entity.OrganizationType;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public record AdminOrganizationListItemDto(
        Long id,
        String code,
        String name,
        OrganizationType type,
        OrganizationStatus status,
        Long ownerId,
        String ownerName,
        String ownerEmail,
        long memberCount,
        long petCount,
        long appointmentCount,
        Instant createdAt
) {
    private static final DateTimeFormatter FMT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.systemDefault());

    public String createdAtFormatted() {
        return createdAt == null ? "—" : FMT.format(createdAt);
    }
}
