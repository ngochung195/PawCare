package com.pawcare.organization.entity;

public enum MembershipStatus {
    ACTIVE("Đang hoạt động"),
    INACTIVE("Tạm ngưng"),
    LEFT("Đã rời khỏi"),
    REMOVED("Đã bị gỡ");

    private final String displayName;

    MembershipStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
