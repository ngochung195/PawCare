package com.pawcare.appointment.dto;

import com.pawcare.appointment.entity.AppointmentTask;
import com.pawcare.appointment.entity.AppointmentTaskStatus;

import java.math.BigDecimal;

public record AppointmentTaskDto(
        Long id,
        Long catalogId,
        String taskNameSnapshot,
        Integer durationMinutesSnapshot,
        BigDecimal priceSnapshot,
        Integer sortOrder,
        AppointmentTaskStatus status
) {

    public static AppointmentTaskDto from(AppointmentTask t) {
        return new AppointmentTaskDto(
                t.getId(),
                t.getCatalog() != null ? t.getCatalog().getId() : null,
                t.getTaskNameSnapshot(),
                t.getDurationMinutesSnapshot(),
                t.getPriceSnapshot(),
                t.getSortOrder(),
                t.getStatus()
        );
    }
}
