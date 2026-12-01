package com.pawcare.notification.entity;

public enum ReminderSourceType {
    CARE_TASK("Lịch chăm sóc"),
    VACCINATION("Tiêm phòng"),
    VET_APPOINTMENT("Lịch khám thú y"),
    CUSTOM("Sự kiện chăm sóc khác");

    private final String displayName;

    ReminderSourceType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
