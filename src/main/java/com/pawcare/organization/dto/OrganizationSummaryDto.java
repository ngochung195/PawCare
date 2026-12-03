package com.pawcare.organization.dto;

import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.entity.OrganizationType;

import java.time.Instant;

public record OrganizationSummaryDto(
        Long id,
        String code,
        String name,
        OrganizationType type,
        OrganizationStatus status,
        Long ownerUserId,
        Long householdId,
        String phone,
        String email,
        String address,
        String timezone,
        Instant createdAt
) {
}
