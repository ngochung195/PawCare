package com.pawcare.journal.dto;

import com.pawcare.appointment.entity.AppointmentStatus;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Controlled customer-facing projection for sharing service outcomes with a Pet Owner.
 * Intentionally excludes internal shop notes, staff reassignment history, internal pricing,
 * and never exposes Household private records.
 */
public record SharedCareSummaryDto(
        String shopName,
        String petName,
        LocalDateTime careDate,
        Integer durationMinutes,
        AppointmentStatus status,
        List<String> serviceNames,
        int completedSteps,
        int totalSteps,
        int beforePhotoCount,
        int afterPhotoCount
) {
}
