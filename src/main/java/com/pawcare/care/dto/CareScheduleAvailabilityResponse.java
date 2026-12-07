package com.pawcare.care.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record CareScheduleAvailabilityResponse(
        AvailabilityMode mode,
        LocalDate date,
        int durationMinutes,
        String operatingOpenTime,
        String operatingCloseTime,
        int slotMinutes,
        Long assignedTo,
        String assignedToName,
        String startTime,
        String endTime,
        LocalDateTime scheduledStartAt,
        LocalDateTime scheduledEndAt,
        boolean crossesMidnight,
        List<BusyIntervalDto> busyIntervals,
        List<TimeSlotDto> slots,
        List<MemberAvailabilityDto> members
) {
}
