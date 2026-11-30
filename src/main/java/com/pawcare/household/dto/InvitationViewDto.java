package com.pawcare.household.dto;

import com.pawcare.household.entity.HouseholdInvitation;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.InvitationStatus;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public record InvitationViewDto(
        Long id,
        Long householdId,
        String householdName,
        String invitedEmail,
        HouseholdRole invitedRole,
        String invitedByName,
        InvitationStatus status,
        Instant expiresAt,
        Instant createdAt
) {
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DISPLAY_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public static InvitationViewDto from(HouseholdInvitation invitation) {
        return new InvitationViewDto(
                invitation.getId(),
                invitation.getHousehold().getId(),
                invitation.getHousehold().getName(),
                invitation.getInvitedEmail(),
                invitation.getInvitedRole(),
                invitation.getInvitedBy().getFullName(),
                invitation.getStatus(),
                invitation.getExpiresAt(),
                invitation.getCreatedAt()
        );
    }

    public String expiresAtFormatted() {
        return expiresAt == null ? "" : DISPLAY_FORMATTER.format(expiresAt.atZone(VN_ZONE));
    }
}
