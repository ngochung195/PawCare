package com.pawcare.execution.dto;

import com.pawcare.appointment.dto.AppointmentSummaryDto;

public record TodayExecutionItemDto(
        AppointmentSummaryDto appointment,
        int totalSteps,
        int resolvedSteps
) {

    public int progressPercent() {
        if (totalSteps <= 0) {
            return appointment.status().name().equals("COMPLETED") ? 100 : 0;
        }
        return (int) Math.round((resolvedSteps * 100.0) / totalSteps);
    }
}
