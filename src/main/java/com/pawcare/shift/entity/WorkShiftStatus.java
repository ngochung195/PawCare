package com.pawcare.shift.entity;

public enum WorkShiftStatus {
    ACTIVE("Đang sử dụng"),
    INACTIVE("Ngừng sử dụng");

    private final String displayName;

    WorkShiftStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
