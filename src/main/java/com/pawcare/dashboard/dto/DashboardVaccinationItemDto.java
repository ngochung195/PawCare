package com.pawcare.dashboard.dto;

import com.pawcare.health.entity.Vaccination;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

public record DashboardVaccinationItemDto(
        Long id,
        Long petId,
        String petName,
        String vaccineName,
        LocalDate nextDueDate,
        String clinicName
) {
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public static DashboardVaccinationItemDto from(Vaccination v) {
        return new DashboardVaccinationItemDto(
                v.getId(),
                v.getPet().getId(),
                v.getPet().getName(),
                v.getVaccineName(),
                v.getNextDueDate(),
                v.getClinicName()
        );
    }

    public String nextDueDateFormatted() {
        return nextDueDate == null ? "" : DATE_FMT.format(nextDueDate);
    }

    public boolean isOverdue() {
        return nextDueDate != null && nextDueDate.isBefore(LocalDate.now());
    }
}
