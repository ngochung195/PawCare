package com.pawcare.household.entity;

public enum HouseholdStatus {
    ACTIVE("Đang hoạt động"),
    LOCKED("Đã khóa"),
    DELETED("Đã xóa");

    private final String displayName;

    HouseholdStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
