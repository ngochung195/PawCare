package com.pawcare.customer.dto;

import com.pawcare.pet.entity.PetGender;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.entity.PetStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record CustomerPetDto(
        Long id,
        String name,
        PetSpecies species,
        String breed,
        PetGender gender,
        BigDecimal weightKg,
        String coatColor,
        String notes,
        String avatarUrl,
        PetStatus status,
        Instant createdAt
) {
}
