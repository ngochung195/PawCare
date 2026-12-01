package com.pawcare.health.dto;

import java.util.List;

public record HealthOverviewDto(
        int totalActiveRecords,
        int totalActiveVaccinations,
        int upcomingMilestonesCount,
        List<HealthRecordDto> allergiesAndConditions,
        List<HealthTimelineItemDto> timeline
) {
}
