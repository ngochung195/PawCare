package com.pawcare.health.entity;

public enum HealthSourceType {
    VET_CLINIC("Phòng khám / Bác sĩ thú y"),
    OWNER("Chủ nuôi ghi nhận");

    private final String displayName;

    HealthSourceType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
