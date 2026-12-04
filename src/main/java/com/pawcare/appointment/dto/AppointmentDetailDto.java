package com.pawcare.appointment.dto;

import com.pawcare.appointment.entity.Appointment;
import com.pawcare.appointment.entity.AppointmentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

public record AppointmentDetailDto(
        Long id,
        Long organizationId,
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
        BigDecimal estimatedTotalPrice,
        AppointmentStatus status,
        String notes,
        Long version,
        String createdByName,
        String updatedByName,
        Instant createdAt,
        Instant updatedAt,
        List<AppointmentTaskDto> tasks
) {

    public boolean isEditable() {
        return status.isEditable();
    }

    public boolean isCancellable() {
        return status.isCancellable();
    }

    public AppointmentForm toForm() {
        AppointmentForm form = new AppointmentForm();
        form.setCustomerId(customerId);
        form.setPetId(petId);
        form.setStartAt(startAt);
        form.setNotes(notes);
        form.setCatalogIds(tasks.stream()
                .map(AppointmentTaskDto::catalogId)
                .filter(Objects::nonNull)
                .toList());
        return form;
    }

    public static AppointmentDetailDto from(Appointment a) {
        List<AppointmentTaskDto> taskDtos = a.getTasks().stream()
                .map(AppointmentTaskDto::from)
                .toList();
        return new AppointmentDetailDto(
                a.getId(),
                a.getOrganization().getId(),
                a.getCustomer().getId(),
                a.getCustomer().getFullName(),
                a.getCustomer().getPhone(),
                a.getPet().getId(),
                a.getPet().getName(),
                a.getPet().getSpecies().getDisplayName(),
                a.getPet().getBreed(),
                a.getStartAt(),
                a.getEndAt(),
                a.getTotalDurationMinutes(),
                a.getEstimatedTotalPrice(),
                a.getStatus(),
                a.getNotes(),
                a.getVersion(),
                a.getCreatedBy().getFullName(),
                a.getUpdatedBy().getFullName(),
                a.getCreatedAt(),
                a.getUpdatedAt(),
                taskDtos
        );
    }
}
