package com.pawcare.organization.entity;

public enum OrganizationStatus {
    ACTIVE("Đang hoạt động"),
    LOCKED("Đã khóa"),
    ARCHIVED("Đã lưu trữ"),
    PENDING_APPROVAL("Chờ phê duyệt");

    private final String displayName;

    OrganizationStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
