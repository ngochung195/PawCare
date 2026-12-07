package com.pawcare.care.dto;

public record TimeSlotDto(
        String startTime,
        String endTime,
        boolean available,
        String unavailableReason,
        String conflictingPetName
) {
}
