package com.pawcare.pet.dto;

import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetGender;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.entity.PetStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Period;

public record PetSummaryDto(
        Long id,
        Long householdId,
        String name,
        String avatarUrl,
        PetSpecies species,
        String breed,
        PetGender gender,
        LocalDate birthDate,
        BigDecimal weightKg,
        String coatColor,
        PetStatus status
) {
    public static PetSummaryDto from(Pet pet) {
        return new PetSummaryDto(
                pet.getId(),
                pet.getHousehold().getId(),
                pet.getName(),
                pet.getAvatarUrl(),
                pet.getSpecies(),
                pet.getBreed(),
                pet.getGender(),
                pet.getBirthDate(),
                pet.getWeightKg(),
                pet.getCoatColor(),
                pet.getStatus()
        );
    }

    public String fallbackAvatarPath() {
        if (species == PetSpecies.DOG) {
            return "/images/placeholders/pet-dog.svg";
        }
        if (species == PetSpecies.CAT) {
            return "/images/placeholders/pet-cat.svg";
        }
        return "/images/placeholders/pet-other.svg";
    }

    public String displayAvatarUrl() {
        return (avatarUrl != null && !avatarUrl.isBlank()) ? avatarUrl : fallbackAvatarPath();
    }

    public String ageLabel() {
        if (birthDate == null) {
            return "Chưa rõ tuổi";
        }
        Period period = Period.between(birthDate, LocalDate.now());
        if (period.getYears() > 0) {
            return period.getMonths() > 0
                    ? period.getYears() + " tuổi " + period.getMonths() + " tháng"
                    : period.getYears() + " tuổi";
        }
        if (period.getMonths() > 0) {
            return period.getMonths() + " tháng";
        }
        return Math.max(period.getDays(), 0) + " ngày";
    }
}
