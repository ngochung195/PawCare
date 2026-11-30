package com.pawcare.household.dto;

import com.pawcare.household.entity.HouseholdRole;

import java.time.Instant;

public record HouseholdSummaryDto(
        Long id,
        String name,
        String description,
        HouseholdRole myRole,
        long memberCount,
        Instant joinedAt
) {
}
