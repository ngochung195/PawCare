package com.pawcare.organization.entity;

public enum OwnershipTransferStatus {
    PENDING("Chờ xác nhận"),
    ACCEPTED("Đã chuyển giao"),
    REJECTED("Đã từ chối"),
    CANCELLED("Đã hủy"),
    EXPIRED("Đã hết hạn");

    private final String displayName;

    OwnershipTransferStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
