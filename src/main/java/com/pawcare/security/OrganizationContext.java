package com.pawcare.security;

import com.pawcare.organization.entity.OrganizationMemberRole;
import com.pawcare.organization.entity.OrganizationType;

/**
 * Immutable verified context for the currently active Organization of an authenticated user.
 * Always derived from database verification, never trusted blindly from client input.
 */
public record OrganizationContext(
        Long organizationId,
        String organizationCode,
        String organizationName,
        OrganizationType organizationType,
        Long currentUserId,
        Long membershipId,
        OrganizationMemberRole memberRole,
        Long householdId
) {
    public boolean isHousehold() {
        return organizationType == OrganizationType.HOUSEHOLD;
    }

    public boolean isPetShop() {
        return organizationType == OrganizationType.PET_SHOP;
    }
}
