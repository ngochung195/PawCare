package com.pawcare.health.dto;

import com.pawcare.health.entity.HealthRecordStatus;
import com.pawcare.health.entity.HealthSourceType;
import com.pawcare.health.entity.Vaccination;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

public record VaccinationDto(
        Long id,
        Long petId,
        String vaccineName,
        LocalDate vaccinatedDate,
        LocalDate nextDueDate,
        String clinicName,
        String batchNumber,
        HealthSourceType sourceType,
        String notes,
        HealthRecordStatus status,
        String recordedByName,
        Instant createdAt
) {
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public static VaccinationDto from(Vaccination v) {
        return new VaccinationDto(
                v.getId(),
                v.getPet().getId(),
                v.getVaccineName(),
                v.getVaccinatedDate(),
                v.getNextDueDate(),
                v.getClinicName(),
                v.getBatchNumber(),
                v.getSourceType(),
                v.getNotes(),
                v.getStatus(),
                v.getCreatedBy().getFullName(),
                v.getCreatedAt()
        );
    }

    public VaccinationForm toForm() {
        VaccinationForm form = new VaccinationForm();
        form.setVaccineName(vaccineName);
        form.setVaccinatedDate(vaccinatedDate);
        form.setNextDueDate(nextDueDate);
        form.setClinicName(clinicName);
        form.setBatchNumber(batchNumber);
        form.setSourceType(sourceType);
        form.setNotes(notes);
        return form;
    }

    public boolean isArchived() {
        return status == HealthRecordStatus.ARCHIVED;
    }

    public String vaccinatedDateFormatted() {
        return vaccinatedDate == null ? "" : DATE_FMT.format(vaccinatedDate);
    }

    public String nextDueDateFormatted() {
        return nextDueDate == null ? null : DATE_FMT.format(nextDueDate);
    }

    public boolean isDueSoon() {
        if (nextDueDate == null || isArchived()) {
            return false;
        }
        LocalDate today = LocalDate.now();
        return !nextDueDate.isBefore(today) && !nextDueDate.isAfter(today.plusDays(14));
    }

    public boolean isOverdue() {
        return nextDueDate != null && !isArchived() && nextDueDate.isBefore(LocalDate.now());
    }
}
