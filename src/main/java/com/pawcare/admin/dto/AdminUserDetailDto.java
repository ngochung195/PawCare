package com.pawcare.admin.dto;

import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.organization.entity.OrganizationMember;
import com.pawcare.organization.entity.OrganizationMemberRole;
import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.entity.OrganizationType;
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
        List<HouseholdMembershipItem> households,
        List<OrganizationMembershipItem> organizations
) {
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public static AdminUserDetailDto from(User u, List<HouseholdMember> memberships, long relatedPetsCount) {
        return from(u, memberships, List.of(), relatedPetsCount);
    }

    public static AdminUserDetailDto from(
            User u,
            List<HouseholdMember> memberships,
            List<OrganizationMember> orgMemberships,
            long relatedPetsCount
    ) {
        List<HouseholdMembershipItem> items = memberships.stream()
                .map(m -> new HouseholdMembershipItem(
                        m.getHousehold().getId(),
                        m.getHousehold().getName(),
                        m.getHousehold().getStatus(),
                        m.getRole(),
                        m.getJoinedAt()
                ))
                .toList();
        List<OrganizationMembershipItem> orgItems = orgMemberships == null ? List.of() : orgMemberships.stream()
                .map(om -> new OrganizationMembershipItem(
                        om.getOrganization().getId(),
                        om.getOrganization().getCode(),
                        om.getOrganization().getName(),
                        om.getOrganization().getType(),
                        om.getOrganization().getStatus(),
                        om.getMemberRole(),
                        om.getJoinedAt()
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
                items,
                orgItems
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

    public record OrganizationMembershipItem(
            Long organizationId,
            String organizationCode,
            String organizationName,
            OrganizationType organizationType,
            OrganizationStatus organizationStatus,
            OrganizationMemberRole memberRole,
            Instant joinedAt
    ) {
        public String joinedAtFormatted() {
            return joinedAt == null ? "—" : DATETIME_FMT.format(joinedAt.atZone(VN_ZONE));
        }
    }
}
