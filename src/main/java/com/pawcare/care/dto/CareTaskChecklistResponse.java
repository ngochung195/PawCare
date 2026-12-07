package com.pawcare.care.dto;

import java.time.LocalDate;
import java.util.List;

public record CareTaskChecklistResponse(
        Long careTaskId,
        LocalDate occurrenceDate,
        int totalSteps,
        int completedSteps,
        int skippedSteps,
        int pendingSteps,
        boolean locked,
        List<CareTaskStepDto> steps
) {
}
