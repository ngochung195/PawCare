package com.pawcare.employee.dto;

import com.pawcare.employee.entity.EmployeeProfile;
import com.pawcare.employee.entity.EmploymentStatus;
import com.pawcare.organization.entity.MembershipStatus;
import com.pawcare.organization.entity.OrganizationMemberRole;

import java.time.Instant;
import java.time.LocalDate;

public record EmployeeDetailDto(
        Long id,
        Long organizationId,
        Long userId,
        String linkedUserEmail,
        String linkedUserFullName,
        Long organizationMemberId,
        OrganizationMemberRole memberRole,
        MembershipStatus memberStatus,
        String employeeCode,
        String fullName,
        String phone,
        String email,
        String jobTitle,
        EmploymentStatus employmentStatus,
        LocalDate hiredAt,
        LocalDate resignedAt,
        Instant createdAt,
        Instant updatedAt
) {

    public boolean hasLinkedUser() {
        return userId != null;
    }

    public boolean isResigned() {
        return employmentStatus == EmploymentStatus.RESIGNED;
    }

    public boolean isActive() {
        return employmentStatus == EmploymentStatus.ACTIVE;
    }

    public boolean canAcceptNewWork() {
        return employmentStatus == EmploymentStatus.ACTIVE;
    }

    public EmployeeForm toForm() {
        EmployeeForm form = new EmployeeForm();
        form.setEmployeeCode(employeeCode);
        form.setFullName(fullName);
        form.setPhone(phone);
        form.setEmail(email);
        form.setJobTitle(jobTitle);
        form.setHiredAt(hiredAt);
        return form;
    }

    public static EmployeeDetailDto from(EmployeeProfile e) {
        return new EmployeeDetailDto(
                e.getId(),
                e.getOrganization().getId(),
                e.getUser() != null ? e.getUser().getId() : null,
                e.getUser() != null ? e.getUser().getEmail() : null,
                e.getUser() != null ? e.getUser().getFullName() : null,
                e.getOrganizationMember() != null ? e.getOrganizationMember().getId() : null,
                e.getOrganizationMember() != null ? e.getOrganizationMember().getMemberRole() : null,
                e.getOrganizationMember() != null ? e.getOrganizationMember().getStatus() : null,
                e.getEmployeeCode(),
                e.getFullName(),
                e.getPhone(),
                e.getEmail(),
                e.getJobTitle(),
                e.getEmploymentStatus(),
                e.getHiredAt(),
                e.getResignedAt(),
                e.getCreatedAt(),
                e.getUpdatedAt()
        );
    }
}
