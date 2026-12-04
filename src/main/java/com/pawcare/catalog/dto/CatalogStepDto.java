package com.pawcare.catalog.dto;

import com.pawcare.catalog.entity.CareTaskStepTemplate;

public record CatalogStepDto(
        Long id,
        Long catalogId,
        Integer stepOrder,
        String title,
        String instructions,
        Integer estimatedMinutes,
        boolean requirePhoto,
        boolean inherited
) {

    public static CatalogStepDto from(CareTaskStepTemplate s, boolean inherited) {
        return new CatalogStepDto(
                s.getId(),
                s.getCatalog().getId(),
                s.getStepOrder(),
                s.getTitle(),
                s.getInstructions(),
                s.getEstimatedMinutes(),
                s.isRequirePhoto(),
                inherited
        );
    }
}
