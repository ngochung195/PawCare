package com.pawcare.execution.dto;

import com.pawcare.appointment.dto.AppointmentDetailDto;
import com.pawcare.appointment.dto.AppointmentStaffDto;

import java.util.List;

public record AppointmentExecutionDto(
        AppointmentDetailDto appointment,
        List<AppointmentStaffDto> activeStaff,
        List<CareTaskExecutionDto> tasks,
        int totalSteps,
        int resolvedSteps,
        int unresolvedRequiredSteps,
        boolean canOperate,
        boolean canSkipRequired
) {

    public int progressPercent() {
        if (totalSteps <= 0) {
            return appointment.status().name().equals("COMPLETED") ? 100 : 0;
        }
        return (int) Math.round((resolvedSteps * 100.0) / totalSteps);
    }

    public boolean canStartAppointment() {
        return canOperate && appointment.status().name().equals("CONFIRMED");
    }

    public boolean canCompleteAppointment() {
        return canOperate
                && appointment.status().name().equals("IN_PROGRESS")
                && unresolvedRequiredSteps == 0;
    }

    public boolean isEditableExecution() {
        return canOperate && appointment.status().name().equals("IN_PROGRESS");
    }
}
