package com.pawcare.execution.dto;

import com.pawcare.execution.entity.CareStepInstance;
import com.pawcare.execution.entity.CareStepStatus;

import java.time.Instant;

public record CareStepInstanceDto(
        Long id,
        Long appointmentTaskId,
        Integer stepOrder,
        String titleSnapshot,
        String instructionsSnapshot,
        boolean requirePhotoSnapshot,
        boolean required,
        CareStepStatus status,
        boolean adHoc,
        Long performedByUserId,
        String performedByName,
        Instant performedAt,
        String notes
) {

    public boolean isResolved() {
        return status != null && status.isResolved();
    }

    public static CareStepInstanceDto from(CareStepInstance s) {
        return new CareStepInstanceDto(
                s.getId(),
                s.getAppointmentTask().getId(),
                s.getStepOrder(),
                s.getTitleSnapshot(),
                s.getInstructionsSnapshot(),
                s.isRequirePhotoSnapshot(),
                s.isRequired(),
                s.getStatus(),
                s.isAdHoc(),
                s.getPerformedBy() != null ? s.getPerformedBy().getId() : null,
                s.getPerformedBy() != null ? s.getPerformedBy().getFullName() : null,
                s.getPerformedAt(),
                s.getNotes()
        );
    }
}
