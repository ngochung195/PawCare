package com.pawcare.admin.dto;

import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.pet.entity.OrganizationPetRelationType;
import com.pawcare.pet.entity.PetGender;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.entity.PetStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

public record AdminPetDetailDto(
        Long id,
        String name,
        String avatarUrl,
        PetSpecies species,
        String breed,
        PetGender gender,
        LocalDate birthDate,
        BigDecimal weightKg,
        String coatColor,
        String description,
        PetStatus status,
        Instant createdAt,
        Instant archivedAt,
        Long householdId,
        String householdName,
        HouseholdStatus householdStatus,
        String ownerSummary,
        Long managingOrganizationId,
        String managingOrganizationName,
        OrganizationType managingOrganizationType,
        List<ServicingOrgItem> servicingOrganizations
) {
    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public record ServicingOrgItem(
            Long organizationId,
            String organizationCode,
            String organizationName,
            OrganizationType organizationType,
            OrganizationPetRelationType relationType
    ) {
    }

    public String createdAtFormatted() {
        return createdAt == null ? "—" : DATE_TIME_FORMATTER.format(createdAt);
    }

    public String archivedAtFormatted() {
        return archivedAt == null ? "—" : DATE_TIME_FORMATTER.format(archivedAt);
    }

    public String birthDateFormatted() {
        return birthDate == null ? "Chưa cập nhật" : DATE_FORMATTER.format(birthDate);
    }

    public String ageLabel() {
        if (birthDate == null) {
            return "Chưa rõ tuổi";
        }
        LocalDate today = LocalDate.now();
        if (birthDate.isAfter(today)) {
            return "Chưa rõ tuổi";
        }
        Period period = Period.between(birthDate, today);
        if (period.getYears() > 0 && period.getMonths() > 0) {
            return period.getYears() + " tuổi " + period.getMonths() + " tháng";
        }
        if (period.getYears() > 0) {
            return period.getYears() + " tuổi";
        }
        if (period.getMonths() > 0) {
            return period.getMonths() + " tháng tuổi";
        }
        return Math.max(period.getDays(), 0) + " ngày tuổi";
    }

    public String weightFormatted() {
        if (weightKg == null) {
            return "Chưa cập nhật";
        }
        return weightKg.stripTrailingZeros().toPlainString() + " kg";
    }

    public String initial() {
        if (name == null || name.isBlank()) {
            return "P";
        }
        return name.trim().substring(0, 1).toUpperCase();
    }
}
