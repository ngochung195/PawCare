package com.pawcare.organization.dto;

import com.pawcare.organization.entity.MembershipStatus;
import com.pawcare.organization.entity.OrganizationMemberRole;

import java.time.Instant;

public record OrganizationMemberDto(
        Long id,
        Long organizationId,
        Long userId,
        String userFullName,
        String userEmail,
        OrganizationMemberRole memberRole,
        MembershipStatus status,
        Instant joinedAt,
        Instant leftAt
) {
}
