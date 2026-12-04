package com.pawcare.appointment.dto;

import com.pawcare.appointment.entity.Appointment;
import com.pawcare.appointment.entity.AppointmentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AppointmentSummaryDto(
        Long id,
        Long organizationId,
        Long customerId,
        String customerName,
        String customerPhone,
        Long petId,
        String petName,
        String petSpeciesName,
        LocalDateTime startAt,
        LocalDateTime endAt,
        Integer totalDurationMinutes,
        BigDecimal estimatedTotalPrice,
        int taskCount,
        AppointmentStatus status
) {

    public static AppointmentSummaryDto from(Appointment a) {
        return new AppointmentSummaryDto(
                a.getId(),
                a.getOrganization().getId(),
                a.getCustomer().getId(),
                a.getCustomer().getFullName(),
                a.getCustomer().getPhone(),
                a.getPet().getId(),
                a.getPet().getName(),
                a.getPet().getSpecies().getDisplayName(),
                a.getStartAt(),
                a.getEndAt(),
                a.getTotalDurationMinutes(),
                a.getEstimatedTotalPrice(),
                a.getTasks() != null ? a.getTasks().size() : 0,
                a.getStatus()
        );
    }
}
