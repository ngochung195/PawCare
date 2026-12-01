package com.pawcare.care.dto;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

public record WeeklyDayScheduleDto(
        LocalDate date,
        String dayLabel,
        boolean today,
        List<CareTaskDto> tasks
) {
    private static final DateTimeFormatter SHORT_FMT = DateTimeFormatter.ofPattern("dd/MM");

    public String shortDate() {
        return SHORT_FMT.format(date);
    }
}
