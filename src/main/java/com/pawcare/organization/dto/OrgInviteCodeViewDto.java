package com.pawcare.organization.dto;

import com.pawcare.organization.entity.InviteCodeStatus;

import java.time.Instant;

public record OrgInviteCodeViewDto(
        Long id,
        String code,
        Long defaultRoleId,
        String defaultRoleCode,
        String defaultRoleName,
        Integer maxUses,
        int usedCount,
        Integer remainingUses,
        Instant expiresAt,
        InviteCodeStatus effectiveStatus,
        String createdByName,
        Instant createdAt
) {
    public boolean isRevocable() {
        return effectiveStatus == InviteCodeStatus.ACTIVE;
    }
}
