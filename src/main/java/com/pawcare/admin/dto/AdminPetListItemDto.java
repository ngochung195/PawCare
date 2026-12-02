package com.pawcare.admin.dto;

import com.pawcare.pet.entity.PetGender;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.entity.PetStatus;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public record AdminPetListItemDto(
        Long id,
        String name,
        String avatarUrl,
        PetSpecies species,
        String breed,
        PetGender gender,
        PetStatus status,
        Long householdId,
        String householdName,
        Instant createdAt
) {
    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.systemDefault());

    public String createdAtFormatted() {
        return createdAt == null ? "—" : DATE_TIME_FORMATTER.format(createdAt);
    }

    public String initial() {
        if (name == null || name.isBlank()) {
            return "P";
        }
        return name.trim().substring(0, 1).toUpperCase();
    }
}
