package com.pawcare.pet.dto;

import com.pawcare.pet.entity.PetOwnerType;
import com.pawcare.pet.entity.PetOwnership;

import java.time.Instant;

public record PetOwnershipDto(
        Long id,
        Long petId,
        PetOwnerType ownerType,
        Long ownerId,
        String ownerName,
        boolean primary,
        Instant startAt,
        Instant endAt,
        Instant createdAt
) {
    public boolean isActive() {
        return endAt == null;
    }

    public static PetOwnershipDto from(PetOwnership entity) {
        return new PetOwnershipDto(
                entity.getId(),
                entity.getPet().getId(),
                entity.getOwnerType(),
                entity.resolveOwnerId(),
                entity.resolveOwnerName(),
                entity.isPrimary(),
                entity.getStartAt(),
                entity.getEndAt(),
                entity.getCreatedAt()
        );
    }
}
