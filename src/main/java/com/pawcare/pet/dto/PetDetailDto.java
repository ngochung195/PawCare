package com.pawcare.pet.dto;

import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetGender;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.entity.PetStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.format.DateTimeFormatter;

public record PetDetailDto(
        Long id,
        Long householdId,
        String householdName,
        String name,
        String avatarUrl,
        PetSpecies species,
        String breed,
        PetGender gender,
        LocalDate birthDate,
        BigDecimal weightKg,
        String coatColor,
        String description,
        String notes,
        PetStatus status,
        Instant archivedAt,
        boolean canManage
) {
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public static PetDetailDto from(Pet pet, boolean canManage) {
        return new PetDetailDto(
                pet.getId(),
                pet.getHousehold().getId(),
                pet.getHousehold().getName(),
                pet.getName(),
                pet.getAvatarUrl(),
                pet.getSpecies(),
                pet.getBreed(),
                pet.getGender(),
                pet.getBirthDate(),
                pet.getWeightKg(),
                pet.getCoatColor(),
                pet.getDescription(),
                pet.getNotes(),
                pet.getStatus(),
                pet.getArchivedAt(),
                canManage
        );
    }

    public PetForm toForm() {
        PetForm form = new PetForm();
        form.setName(this.name);
        form.setSpecies(this.species);
        form.setBreed(this.breed);
        form.setGender(this.gender);
        form.setBirthDate(this.birthDate);
        form.setWeightKg(this.weightKg);
        form.setCoatColor(this.coatColor);
        form.setDescription(this.description);
        form.setNotes(this.notes);
        form.setAvatarUrl(this.avatarUrl);
        return form;
    }

    public boolean isArchived() {
        return status == PetStatus.ARCHIVED;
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

    public String birthDateFormatted() {
        return birthDate == null ? "Chưa cập nhật" : DATE_FORMATTER.format(birthDate);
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
