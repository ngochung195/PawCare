package com.pawcare.notification.entity;

public enum ReminderStatus {
    PENDING("Chờ nhắc"),
    PROCESSING("Đang xử lý"),
    SENT("Đã gửi thông báo"),
    CANCELLED("Đã hủy");

    private final String displayName;

    ReminderStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
