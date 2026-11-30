package com.pawcare.household.dto;

import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.HouseholdStatus;

import java.time.Instant;
import java.util.List;

public record HouseholdDetailDto(
        Long id,
        String name,
        String description,
        HouseholdStatus status,
        HouseholdRole currentUserRole,
        Long currentUserId,
        Instant createdAt,
        List<MemberViewDto> members,
        List<InvitationViewDto> pendingInvitations
) {
    public boolean isOwner() {
        return currentUserRole == HouseholdRole.OWNER;
    }

    public boolean isLocked() {
        return status == HouseholdStatus.LOCKED;
    }

    public HouseholdForm toForm() {
        HouseholdForm form = new HouseholdForm();
        form.setName(this.name);
        form.setDescription(this.description);
        return form;
    }
}
