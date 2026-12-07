package com.pawcare.care.dto;

import java.time.LocalDateTime;
import java.util.List;

public record MemberAvailabilityDto(
        Long userId,
        String fullName,
        String avatarUrl,
        String role,
        boolean assignable,
        boolean available,
        String unavailableReason,
        LocalDateTime busyStart,
        LocalDateTime busyEnd,
        String busyPetName,
        List<BusyIntervalDto> busyIntervals
) {
}
