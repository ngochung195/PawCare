package com.pawcare.notification.entity;

public enum NotificationStatus {
    UNREAD("Chưa đọc"),
    READ("Đã đọc");

    private final String displayName;

    NotificationStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
