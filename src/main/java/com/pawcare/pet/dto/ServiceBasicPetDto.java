package com.pawcare.pet.dto;

import com.pawcare.pet.entity.OrganizationPetLink;
import com.pawcare.pet.entity.OrganizationPetLinkStatus;
import com.pawcare.pet.entity.OrganizationPetRelationType;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetAccessScope;
import com.pawcare.pet.entity.PetGender;
import com.pawcare.pet.entity.PetSpecies;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;

/**
 * Strict privacy-boundary projection for Pet Shop SERVICE_BASIC access.
 * Intentionally excludes private Pet notes, Household Expenses, Health Records,
 * private Vaccination Records, and Household Member details.
 */
public record ServiceBasicPetDto(
        Long linkId,
        Long organizationId,
        Long petId,
        OrganizationPetRelationType relationType,
        PetAccessScope accessScope,
        OrganizationPetLinkStatus linkStatus,
        String name,
        String avatarUrl,
        PetSpecies species,
        String breed,
        PetGender gender,
        LocalDate birthDate,
        String ageDisplay,
        BigDecimal weightKg,
        String sharedAllergies,
        String sharedCareNotes,
        boolean shareVaccinations,
        Instant linkedAt,
        Instant endedAt
) {

    public static ServiceBasicPetDto from(OrganizationPetLink link) {
        Pet pet = link.getPet();
        return new ServiceBasicPetDto(
                link.getId(),
                link.getOrganization().getId(),
                pet.getId(),
                link.getRelationType(),
                link.getAccessScope(),
                link.getStatus(),
                pet.getName(),
                pet.getAvatarUrl(),
                pet.getSpecies(),
                pet.getBreed(),
                pet.getGender(),
                pet.getBirthDate(),
                formatAge(pet.getBirthDate()),
                pet.getWeightKg(),
                link.getSharedAllergies(),
                link.getSharedCareNotes(),
                link.isShareVaccinations(),
                link.getCreatedAt(),
                link.getEndedAt()
        );
    }

    private static String formatAge(LocalDate birthDate) {
        if (birthDate == null || birthDate.isAfter(LocalDate.now())) {
            return null;
        }
        Period period = Period.between(birthDate, LocalDate.now());
        if (period.getYears() > 0 && period.getMonths() > 0) {
            return period.getYears() + " tuổi " + period.getMonths() + " tháng";
        }
        if (period.getYears() > 0) {
            return period.getYears() + " tuổi";
        }
        if (period.getMonths() > 0) {
            return period.getMonths() + " tháng";
        }
        return Math.max(period.getDays(), 1) + " ngày";
    }
}
