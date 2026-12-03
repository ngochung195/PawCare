package com.pawcare.organization.mapper;

import com.pawcare.organization.dto.OrganizationMemberDto;
import com.pawcare.organization.dto.UserOrganizationMembershipDto;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationMember;
import com.pawcare.user.entity.User;
import org.springframework.stereotype.Component;

@Component
public class OrganizationMemberMapper {

    public OrganizationMemberDto toMemberDto(OrganizationMember member) {
        User user = member.getUser();
        return new OrganizationMemberDto(
                member.getId(),
                member.getOrganization().getId(),
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                member.getMemberRole(),
                member.getStatus(),
                member.getJoinedAt(),
                member.getLeftAt()
        );
    }

    public UserOrganizationMembershipDto toUserOrganizationDto(OrganizationMember member) {
        Organization org = member.getOrganization();
        return new UserOrganizationMembershipDto(
                member.getId(),
                org.getId(),
                org.getCode(),
                org.getName(),
                org.getType(),
                org.getStatus(),
                member.getMemberRole(),
                member.getStatus(),
                member.getJoinedAt()
        );
    }
}
