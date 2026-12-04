package com.pawcare.organization.dto;

import com.pawcare.organization.entity.OrganizationType;

/**
 * Minimal public preview for a validated invite code.
 * Intentionally omits internal organization ID, owner, member count, or internal settings.
 */
public record InviteCodePublicPreviewDto(
        String code,
        String organizationName,
        OrganizationType organizationType,
        String defaultRoleName
) {
}
