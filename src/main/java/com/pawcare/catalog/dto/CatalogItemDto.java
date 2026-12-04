package com.pawcare.catalog.dto;

import com.pawcare.catalog.entity.CareTaskCatalog;
import com.pawcare.catalog.entity.CatalogItemStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record CatalogItemDto(
        Long id,
        Long organizationId,
        Long parentCatalogId,
        String parentCatalogName,
        String code,
        String name,
        String description,
        Integer defaultDurationMinutes,
        BigDecimal basePrice,
        CatalogItemStatus status,
        Instant createdAt,
        Instant updatedAt
) {

    public boolean isSystemCatalog() {
        return organizationId == null;
    }

    public boolean isCustomizedFromSystem() {
        return organizationId != null && parentCatalogId != null;
    }

    public boolean isActive() {
        return status == CatalogItemStatus.ACTIVE;
    }

    public CatalogItemForm toForm() {
        CatalogItemForm form = new CatalogItemForm();
        form.setCode(code);
        form.setName(name);
        form.setDescription(description);
        form.setDefaultDurationMinutes(defaultDurationMinutes);
        form.setBasePrice(basePrice);
        return form;
    }

    public static CatalogItemDto from(CareTaskCatalog c) {
        return new CatalogItemDto(
                c.getId(),
                c.getOrganization() != null ? c.getOrganization().getId() : null,
                c.getParentCatalog() != null ? c.getParentCatalog().getId() : null,
                c.getParentCatalog() != null ? c.getParentCatalog().getName() : null,
                c.getCode(),
                c.getName(),
                c.getDescription(),
                c.getDefaultDurationMinutes(),
                c.getBasePrice(),
                c.getStatus(),
                c.getCreatedAt(),
                c.getUpdatedAt()
        );
    }
}
