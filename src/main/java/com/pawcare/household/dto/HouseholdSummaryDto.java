package com.pawcare.household.dto;

import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.HouseholdStatus;

import java.time.Instant;

public record HouseholdSummaryDto(
        Long id,
        String name,
        String description,
        HouseholdStatus status,
        HouseholdRole myRole,
        long memberCount,
        Instant joinedAt
) {
    public boolean isLocked() {
        return status == HouseholdStatus.LOCKED;
    }

    public boolean isOwner() {
        return myRole == HouseholdRole.OWNER;
    }
}
