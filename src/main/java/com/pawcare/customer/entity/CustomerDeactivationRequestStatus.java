package com.pawcare.customer.entity;

public enum CustomerDeactivationRequestStatus {
    PENDING("Chờ quản lý duyệt"),
    APPROVED("Đã duyệt vô hiệu hóa"),
    REJECTED("Đã từ chối");

    private final String displayName;

    CustomerDeactivationRequestStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
