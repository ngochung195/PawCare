package com.pawcare.admin.dto;

import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

public record AdminUserDetailDto(
        Long id,
        String fullName,
        String email,
        String phone,
        SystemRole role,
        UserStatus status,
        Instant createdAt,
        long relatedPetsCount,
        List<HouseholdMembershipItem> households
) {
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public static AdminUserDetailDto from(User u, List<HouseholdMember> memberships, long relatedPetsCount) {
        List<HouseholdMembershipItem> items = memberships.stream()
                .map(m -> new HouseholdMembershipItem(
                        m.getHousehold().getId(),
                        m.getHousehold().getName(),
                        m.getHousehold().getStatus(),
                        m.getRole(),
                        m.getJoinedAt()
                ))
                .toList();
        return new AdminUserDetailDto(
                u.getId(),
                u.getFullName(),
                u.getEmail(),
                u.getPhone(),
                u.getRole(),
                u.getStatus(),
                u.getCreatedAt(),
                relatedPetsCount,
                items
        );
    }

    public String createdAtFormatted() {
        return createdAt == null ? "—" : DATETIME_FMT.format(createdAt.atZone(VN_ZONE));
    }

    public record HouseholdMembershipItem(
            Long householdId,
            String householdName,
            HouseholdStatus householdStatus,
            HouseholdRole householdRole,
            Instant joinedAt
    ) {
        public String joinedAtFormatted() {
            return joinedAt == null ? "—" : DATETIME_FMT.format(joinedAt.atZone(VN_ZONE));
        }
    }
}
