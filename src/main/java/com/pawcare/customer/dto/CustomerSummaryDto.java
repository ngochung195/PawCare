package com.pawcare.customer.dto;

import com.pawcare.customer.entity.CustomerStatus;

import java.time.Instant;

public record CustomerSummaryDto(
        Long id,
        Long organizationId,
        Long linkedUserId,
        String fullName,
        String phone,
        String email,
        String address,
        CustomerStatus status,
        long petCount,
        String createdByName,
        Instant createdAt
) {
    public boolean isActive() {
        return status == CustomerStatus.ACTIVE;
    }

    public boolean hasLinkedUser() {
        return linkedUserId != null;
    }
}
