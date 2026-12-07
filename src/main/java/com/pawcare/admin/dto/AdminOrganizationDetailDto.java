package com.pawcare.admin.dto;

import com.pawcare.expense.dto.CurrencyFormatter;
import com.pawcare.organization.entity.MembershipStatus;
import com.pawcare.organization.entity.OrganizationMemberRole;
import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.entity.PetStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

public record AdminOrganizationDetailDto(
        Long id,
        String code,
        String name,
        OrganizationType type,
        OrganizationStatus status,
        String phone,
        String email,
        String address,
        String timezone,
        Long ownerId,
        String ownerName,
        String ownerEmail,
        long memberCount,
        long petCount,
        long appointmentCount,
        long careTaskCount,
        long healthRecordCount,
        BigDecimal totalExpenseAmount,
        Instant createdAt,
        List<MemberRow> members,
        List<PetRow> pets,
        List<AdminAuditLogDto> recentAuditLogs
) {
    private static final DateTimeFormatter FMT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.systemDefault());

    public record MemberRow(
            Long userId,
            String fullName,
            String email,
            OrganizationMemberRole role,
            MembershipStatus status,
            Instant joinedAt
    ) {
        public String joinedAtFormatted() {
            return joinedAt == null ? "—" : FMT.format(joinedAt);
        }
    }

    public record PetRow(
            Long id,
            String name,
            PetSpecies species,
            String breed,
            PetStatus status
    ) {
    }

    public String createdAtFormatted() {
        return createdAt == null ? "—" : FMT.format(createdAt);
    }

    public String totalExpenseFormatted() {
        return CurrencyFormatter.formatVnd(totalExpenseAmount == null ? BigDecimal.ZERO : totalExpenseAmount);
    }
}
