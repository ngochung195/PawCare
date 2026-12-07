package com.pawcare.care.dto;

import com.pawcare.care.entity.CareTaskItem;
import com.pawcare.care.entity.CareTaskType;

public record CareTaskItemDto(
        Long id,
        Long catalogId,
        String itemNameSnapshot,
        CareTaskType taskTypeSnapshot,
        Integer durationMinutesSnapshot,
        Integer sortOrder
) {

    public static CareTaskItemDto from(CareTaskItem item) {
        return new CareTaskItemDto(
                item.getId(),
                item.getCatalog() != null ? item.getCatalog().getId() : null,
                item.getItemNameSnapshot(),
                item.getTaskTypeSnapshot(),
                item.getDurationMinutesSnapshot(),
                item.getSortOrder()
        );
    }
}
