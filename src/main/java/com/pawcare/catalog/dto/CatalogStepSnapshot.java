package com.pawcare.catalog.dto;

import com.pawcare.catalog.entity.CareTaskStepTemplate;

/**
 * Immutable execution step snapshot created when a catalog service is booked into an Appointment.
 * Subsequent edits or deletions to CareTaskStepTemplate NEVER mutate historical snapshots.
 */
public record CatalogStepSnapshot(
        int stepOrder,
        String title,
        String instructions,
        int estimatedMinutes,
        boolean requirePhoto,
        Long sourceStepTemplateId
) {

    public static CatalogStepSnapshot from(CareTaskStepTemplate template) {
        return new CatalogStepSnapshot(
                template.getStepOrder(),
                template.getTitle(),
                template.getInstructions(),
                template.getEstimatedMinutes(),
                template.isRequirePhoto(),
                template.getId()
        );
    }
}
