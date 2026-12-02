package com.pawcare.admin.dto;

import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.pet.entity.PetGender;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.user.entity.UserStatus;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

public record AdminHouseholdDetailDto(
        Long id,
        String name,
        String description,
        HouseholdStatus status,
        Instant createdAt,
        Instant archivedAt,
        Long ownerId,
        String ownerName,
        String ownerEmail,
        List<MemberItem> members,
        List<PetItem> pets,
        long totalCareTasks,
        long totalHealthRecords,
        long totalExpensesCount,
        BigDecimal totalExpenseAmount
) {
    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.systemDefault());
    private static final Locale VI_VN = Locale.forLanguageTag("vi-VN");

    public String createdAtFormatted() {
        return createdAt == null ? "—" : DATE_TIME_FORMATTER.format(createdAt);
    }

    public String archivedAtFormatted() {
        return archivedAt == null ? "—" : DATE_TIME_FORMATTER.format(archivedAt);
    }

    public String totalExpenseFormatted() {
        BigDecimal safe = totalExpenseAmount == null ? BigDecimal.ZERO : totalExpenseAmount;
        NumberFormat nf = NumberFormat.getNumberInstance(VI_VN);
        nf.setMaximumFractionDigits(0);
        return nf.format(safe) + " đ";
    }

    public record MemberItem(
            Long userId,
            String fullName,
            String email,
            HouseholdRole householdRole,
            UserStatus userStatus,
            Instant joinedAt
    ) {
        public String joinedAtFormatted() {
            return joinedAt == null ? "—" : DATE_TIME_FORMATTER.format(joinedAt);
        }
    }

    public record PetItem(
            Long id,
            String name,
            PetSpecies species,
            String breed,
            PetGender gender,
            PetStatus status,
            Instant createdAt
    ) {
        public String createdAtFormatted() {
            return createdAt == null ? "—" : DATE_TIME_FORMATTER.format(createdAt);
        }
    }
}
