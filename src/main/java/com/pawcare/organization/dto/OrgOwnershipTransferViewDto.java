package com.pawcare.organization.dto;

import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.entity.OwnershipTransferStatus;

import java.time.Instant;

public record OrgOwnershipTransferViewDto(
        Long id,
        Long organizationId,
        String organizationName,
        OrganizationType organizationType,
        Long fromUserId,
        String fromUserName,
        String fromUserEmail,
        Long toUserId,
        String toUserName,
        String toUserEmail,
        OwnershipTransferStatus effectiveStatus,
        String note,
        Instant expiresAt,
        Instant respondedAt,
        Instant createdAt
) {
    public boolean isPending() {
        return effectiveStatus == OwnershipTransferStatus.PENDING;
    }
}
