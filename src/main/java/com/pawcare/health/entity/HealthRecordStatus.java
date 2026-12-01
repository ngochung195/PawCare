package com.pawcare.health.entity;

public enum HealthRecordStatus {
    ACTIVE("Đang hiển thị"),
    ARCHIVED("Đã lưu trữ");

    private final String displayName;

    HealthRecordStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
