package com.pawcare.organization.entity;

public enum InviteCodeStatus {
    ACTIVE("Đang hoạt động"),
    REVOKED("Đã vô hiệu hóa"),
    EXPIRED("Đã hết hạn"),
    EXHAUSTED("Đã hết lượt");

    private final String displayName;

    InviteCodeStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
