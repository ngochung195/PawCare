package com.pawcare.customer.dto;

import com.pawcare.customer.entity.CustomerStatus;

import java.time.Instant;
import java.util.List;

public record CustomerDetailDto(
        Long id,
        Long organizationId,
        Long linkedUserId,
        String linkedUserEmail,
        String fullName,
        String phone,
        String email,
        String address,
        String notes,
        CustomerStatus status,
        String createdByName,
        Instant createdAt,
        Instant updatedAt,
        List<CustomerPetDto> pets
) {
    public boolean isActive() {
        return status == CustomerStatus.ACTIVE;
    }

    public boolean hasLinkedUser() {
        return linkedUserId != null;
    }

    public CustomerForm toForm() {
        CustomerForm form = new CustomerForm();
        form.setFullName(fullName);
        form.setPhone(phone);
        form.setEmail(email);
        form.setAddress(address);
        form.setNotes(notes);
        return form;
    }
}
