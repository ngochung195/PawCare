package com.pawcare.health.dto;

import com.pawcare.health.entity.HealthRecord;
import com.pawcare.health.entity.HealthRecordStatus;
import com.pawcare.health.entity.HealthRecordType;
import com.pawcare.health.entity.HealthSourceType;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public record HealthRecordDto(
        Long id,
        Long petId,
        HealthRecordType recordType,
        String title,
        String description,
        HealthSourceType sourceType,
        String sourceName,
        LocalDate visitDate,
        LocalDate followUpDate,
        Instant recordedAt,
        HealthRecordStatus status,
        String recordedByName
) {
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    public static HealthRecordDto from(HealthRecord hr) {
        return new HealthRecordDto(
                hr.getId(),
                hr.getPet().getId(),
                hr.getRecordType(),
                hr.getTitle(),
                hr.getDescription(),
                hr.getSourceType(),
                hr.getSourceName(),
                hr.getVisitDate(),
                hr.getFollowUpDate(),
                hr.getRecordedAt(),
                hr.getStatus(),
                hr.getCreatedBy().getFullName()
        );
    }

    public HealthRecordForm toForm() {
        HealthRecordForm form = new HealthRecordForm();
        form.setRecordType(recordType);
        form.setTitle(title);
        form.setDescription(description);
        form.setSourceType(sourceType);
        form.setSourceName(sourceName);
        form.setVisitDate(visitDate);
        form.setFollowUpDate(followUpDate);
        return form;
    }

    public boolean isArchived() {
        return status == HealthRecordStatus.ARCHIVED;
    }

    public String visitDateFormatted() {
        return visitDate == null ? "" : DATE_FMT.format(visitDate);
    }

    public String followUpDateFormatted() {
        return followUpDate == null ? null : DATE_FMT.format(followUpDate);
    }

    public String recordedAtFormatted() {
        return recordedAt == null ? "" : DATETIME_FMT.format(recordedAt.atZone(VN_ZONE));
    }
}
