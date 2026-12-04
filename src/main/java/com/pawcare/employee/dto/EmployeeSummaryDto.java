package com.pawcare.employee.dto;

import com.pawcare.employee.entity.EmployeeProfile;
import com.pawcare.employee.entity.EmploymentStatus;

import java.time.Instant;
import java.time.LocalDate;

public record EmployeeSummaryDto(
        Long id,
        Long organizationId,
        Long userId,
        String linkedUserEmail,
        Long organizationMemberId,
        String employeeCode,
        String fullName,
        String phone,
        String email,
        String jobTitle,
        EmploymentStatus employmentStatus,
        LocalDate hiredAt,
        LocalDate resignedAt,
        Instant createdAt
) {

    public boolean hasLinkedUser() {
        return userId != null;
    }

    public boolean isResigned() {
        return employmentStatus == EmploymentStatus.RESIGNED;
    }

    public boolean canAcceptNewWork() {
        return employmentStatus == EmploymentStatus.ACTIVE;
    }

    public static EmployeeSummaryDto from(EmployeeProfile e) {
        return new EmployeeSummaryDto(
                e.getId(),
                e.getOrganization().getId(),
                e.getUser() != null ? e.getUser().getId() : null,
                e.getUser() != null ? e.getUser().getEmail() : null,
                e.getOrganizationMember() != null ? e.getOrganizationMember().getId() : null,
                e.getEmployeeCode(),
                e.getFullName(),
                e.getPhone(),
                e.getEmail(),
                e.getJobTitle(),
                e.getEmploymentStatus(),
                e.getHiredAt(),
                e.getResignedAt(),
                e.getCreatedAt()
        );
    }
}
