package com.pawcare.shift.dto;

import com.pawcare.shift.entity.WorkShift;
import com.pawcare.shift.entity.WorkShiftStatus;

import java.time.LocalTime;

public record WorkShiftDto(
        Long id,
        Long organizationId,
        String name,
        LocalTime startTime,
        LocalTime endTime,
        boolean overnight,
        WorkShiftStatus status
) {

    public boolean isActive() {
        return status == WorkShiftStatus.ACTIVE;
    }

    public static WorkShiftDto from(WorkShift s) {
        return new WorkShiftDto(
                s.getId(),
                s.getOrganization().getId(),
                s.getName(),
                s.getStartTime(),
                s.getEndTime(),
                s.isOvernight(),
                s.getStatus()
        );
    }
}
