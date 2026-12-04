package com.pawcare.shift.dto;

import com.pawcare.shift.entity.ShiftAssignment;
import com.pawcare.shift.entity.ShiftAssignmentStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record ShiftAssignmentDto(
        Long id,
        Long organizationId,
        Long shiftId,
        String shiftName,
        boolean overnight,
        Long employeeId,
        String employeeCode,
        String employeeName,
        String employeeJobTitle,
        LocalDate workDate,
        LocalDateTime startAt,
        LocalDateTime endAt,
        ShiftAssignmentStatus status,
        String notes,
        String createdByName
) {

    public boolean canStart() {
        return status == ShiftAssignmentStatus.SCHEDULED;
    }

    public boolean canComplete() {
        return status == ShiftAssignmentStatus.WORKING;
    }

    public boolean canMarkAbsent() {
        return status == ShiftAssignmentStatus.SCHEDULED;
    }

    public boolean canCancelOrReassign() {
        return status == ShiftAssignmentStatus.SCHEDULED;
    }

    public static ShiftAssignmentDto from(ShiftAssignment sa) {
        return new ShiftAssignmentDto(
                sa.getId(),
                sa.getOrganization().getId(),
                sa.getShift().getId(),
                sa.getShift().getName(),
                sa.getShift().isOvernight(),
                sa.getEmployee().getId(),
                sa.getEmployee().getEmployeeCode(),
                sa.getEmployee().getFullName(),
                sa.getEmployee().getJobTitle(),
                sa.getWorkDate(),
                sa.getStartAt(),
                sa.getEndAt(),
                sa.getStatus(),
                sa.getNotes(),
                sa.getCreatedBy().getFullName()
        );
    }
}
