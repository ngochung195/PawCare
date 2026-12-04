package com.pawcare.catalog.entity;

public enum CatalogItemStatus {
    ACTIVE("Đang hoạt động"),
    INACTIVE("Ngừng cung cấp");

    private final String displayName;

    CatalogItemStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
