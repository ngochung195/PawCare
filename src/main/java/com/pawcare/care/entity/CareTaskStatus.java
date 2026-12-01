package com.pawcare.care.entity;

public enum CareTaskStatus {
    PENDING("Chờ thực hiện"),
    COMPLETED("Đã hoàn thành"),
    MISSED("Bỏ lỡ"),
    CANCELLED("Đã hủy");

    private final String displayName;

    CareTaskStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
