package com.pawcare.care.dto;

import java.time.LocalDateTime;

public record BusyIntervalDto(
        Long taskId,
        String taskTitle,
        String petName,
        LocalDateTime startAt,
        LocalDateTime endAt,
        String startTimeLabel,
        String endTimeLabel,
        boolean crossesMidnight,
        boolean recurring
) {
}
