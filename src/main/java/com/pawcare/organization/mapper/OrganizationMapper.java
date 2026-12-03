package com.pawcare.organization.mapper;

import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.Organization;
import org.springframework.stereotype.Component;

@Component
public class OrganizationMapper {

    public OrganizationSummaryDto toSummary(Organization org, Long householdId) {
        return new OrganizationSummaryDto(
                org.getId(),
                org.getCode(),
                org.getName(),
                org.getType(),
                org.getStatus(),
                org.getOwner() != null ? org.getOwner().getId() : null,
                householdId,
                org.getPhone(),
                org.getEmail(),
                org.getAddress(),
                org.getTimezone(),
                org.getCreatedAt()
        );
    }
}
