package com.pawcare.household.dto;

import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;

import java.time.Instant;

public record MemberViewDto(
        Long memberId,
        Long userId,
        String fullName,
        String email,
        String avatarUrl,
        HouseholdRole role,
        Instant joinedAt
) {
    public static MemberViewDto from(HouseholdMember member) {
        return new MemberViewDto(
                member.getId(),
                member.getUser().getId(),
                member.getUser().getFullName(),
                member.getUser().getEmail(),
                member.getUser().getAvatarUrl(),
                member.getRole(),
                member.getJoinedAt()
        );
    }
}
