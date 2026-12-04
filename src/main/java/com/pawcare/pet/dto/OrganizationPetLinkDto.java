package com.pawcare.pet.dto;

import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.pet.entity.OrganizationPetLink;
import com.pawcare.pet.entity.OrganizationPetLinkStatus;
import com.pawcare.pet.entity.OrganizationPetRelationType;
import com.pawcare.pet.entity.PetAccessScope;

import java.time.Instant;

public record OrganizationPetLinkDto(
        Long id,
        Long organizationId,
        String organizationName,
        OrganizationType organizationType,
        Long petId,
        OrganizationPetRelationType relationType,
        PetAccessScope accessScope,
        OrganizationPetLinkStatus status,
        String sharedAllergies,
        String sharedCareNotes,
        boolean shareVaccinations,
        Instant createdAt,
        Instant endedAt
) {

    public static OrganizationPetLinkDto from(OrganizationPetLink link) {
        return new OrganizationPetLinkDto(
                link.getId(),
                link.getOrganization().getId(),
                link.getOrganization().getName(),
                link.getOrganization().getType(),
                link.getPet().getId(),
                link.getRelationType(),
                link.getAccessScope(),
                link.getStatus(),
                link.getSharedAllergies(),
                link.getSharedCareNotes(),
                link.isShareVaccinations(),
                link.getCreatedAt(),
                link.getEndedAt()
        );
    }
}
