package com.pawcare.appointment.dto;

import com.pawcare.appointment.entity.AppointmentStaff;
import com.pawcare.appointment.entity.AppointmentStaffStatus;
import com.pawcare.appointment.entity.StaffAssignmentRole;

import java.time.Instant;

public record AppointmentStaffDto(
        Long id,
        Long appointmentId,
        Long employeeId,
        String employeeCode,
        String employeeName,
        String employeeJobTitle,
        StaffAssignmentRole assignmentRole,
        AppointmentStaffStatus status,
        String assignedByName,
        Instant assignedAt,
        Instant unassignedAt
) {

    public boolean isActive() {
        return status == AppointmentStaffStatus.ACTIVE;
    }

    public static AppointmentStaffDto from(AppointmentStaff ast) {
        return new AppointmentStaffDto(
                ast.getId(),
                ast.getAppointment().getId(),
                ast.getEmployee().getId(),
                ast.getEmployee().getEmployeeCode(),
                ast.getEmployee().getFullName(),
                ast.getEmployee().getJobTitle(),
                ast.getAssignmentRole(),
                ast.getStatus(),
                ast.getAssignedBy().getFullName(),
                ast.getAssignedAt(),
                ast.getUnassignedAt()
        );
    }
}
