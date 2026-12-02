package com.pawcare.dashboard.dto;

import com.pawcare.health.entity.HealthRecord;
import com.pawcare.health.entity.HealthRecordType;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

public record DashboardHealthItemDto(
        Long id,
        Long petId,
        String petName,
        HealthRecordType recordType,
        String title,
        LocalDate visitDate,
        String recordedByName
) {
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public static DashboardHealthItemDto from(HealthRecord hr) {
        return new DashboardHealthItemDto(
                hr.getId(),
                hr.getPet().getId(),
                hr.getPet().getName(),
                hr.getRecordType(),
                hr.getTitle(),
                hr.getVisitDate(),
                hr.getCreatedBy().getFullName()
        );
    }

    public String visitDateFormatted() {
        return visitDate == null ? "" : DATE_FMT.format(visitDate);
    }
}
