package com.pawcare.organization.dto;

import com.pawcare.organization.entity.JoinRequestStatus;
import com.pawcare.organization.entity.OrganizationType;

import java.time.Instant;

public record OrgJoinRequestViewDto(
        Long id,
        Long organizationId,
        String organizationName,
        OrganizationType organizationType,
        String inviteCode,
        String defaultRoleCode,
        String defaultRoleName,
        Long requesterUserId,
        String requesterName,
        String requesterEmail,
        JoinRequestStatus status,
        String message,
        String reviewedByName,
        Instant reviewedAt,
        Instant createdAt
) {
    public boolean isPending() {
        return status == JoinRequestStatus.PENDING;
    }
}
