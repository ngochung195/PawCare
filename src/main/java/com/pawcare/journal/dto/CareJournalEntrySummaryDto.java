package com.pawcare.journal.dto;

import com.pawcare.appointment.entity.AppointmentStatus;

import java.time.LocalDateTime;
import java.util.List;

public record CareJournalEntrySummaryDto(
        Long appointmentId,
        Long customerId,
        String customerName,
        String customerPhone,
        Long petId,
        String petName,
        String petSpeciesName,
        String petBreed,
        LocalDateTime startAt,
        LocalDateTime endAt,
        Integer totalDurationMinutes,
        AppointmentStatus status,
        List<String> serviceNames,
        List<String> staffNames,
        int totalSteps,
        int completedSteps,
        int beforePhotoCount,
        int afterPhotoCount,
        int otherPhotoCount,
        String notes
) {

    public int totalPhotoCount() {
        return beforePhotoCount + afterPhotoCount + otherPhotoCount;
    }
}
