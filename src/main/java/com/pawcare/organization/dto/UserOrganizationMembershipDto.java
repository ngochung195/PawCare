package com.pawcare.organization.dto;

import com.pawcare.organization.entity.MembershipStatus;
import com.pawcare.organization.entity.OrganizationMemberRole;
import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.entity.OrganizationType;

import java.time.Instant;

public record UserOrganizationMembershipDto(
        Long membershipId,
        Long organizationId,
        String organizationCode,
        String organizationName,
        OrganizationType organizationType,
        OrganizationStatus organizationStatus,
        OrganizationMemberRole memberRole,
        MembershipStatus membershipStatus,
        Instant joinedAt
) {
}
