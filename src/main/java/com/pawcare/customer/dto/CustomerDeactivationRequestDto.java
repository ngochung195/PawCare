package com.pawcare.customer.dto;

import com.pawcare.customer.entity.CustomerDeactivationRequest;
import com.pawcare.customer.entity.CustomerDeactivationRequestStatus;

import java.time.Instant;

public record CustomerDeactivationRequestDto(
        Long id,
        Long organizationId,
        Long customerId,
        String customerName,
        String customerPhone,
        Long requestedById,
        String requestedByName,
        String reason,
        CustomerDeactivationRequestStatus status,
        String reviewedByName,
        Instant createdAt,
        Instant reviewedAt
) {

    public static CustomerDeactivationRequestDto from(CustomerDeactivationRequest req) {
        return new CustomerDeactivationRequestDto(
                req.getId(),
                req.getOrganization().getId(),
                req.getCustomer().getId(),
                req.getCustomer().getFullName(),
                req.getCustomer().getPhone(),
                req.getRequestedBy().getId(),
                req.getRequestedBy().getFullName(),
                req.getReason(),
                req.getStatus(),
                req.getReviewedBy() != null ? req.getReviewedBy().getFullName() : null,
                req.getCreatedAt(),
                req.getReviewedAt()
        );
    }
}
