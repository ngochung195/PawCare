package com.pawcare.appointment.dto;

import com.pawcare.employee.entity.EmploymentStatus;

public record EmployeeAvailabilityDto(
        Long employeeId,
        String employeeCode,
        String fullName,
        String jobTitle,
        EmploymentStatus employmentStatus,
        boolean available,
        String unavailableReason
) {
}
