package com.pawcare.care.entity;

public enum RecurrenceType {
    NONE("Một lần (không lặp)"),
    DAILY("Hàng ngày"),
    WEEKLY("Hàng tuần"),
    MONTHLY("Hàng tháng"),
    CUSTOM_DAYS("Chu kỳ tùy chỉnh (mỗi N ngày)");

    private final String displayName;

    RecurrenceType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean isRecurring() {
        return this != NONE;
    }
}
