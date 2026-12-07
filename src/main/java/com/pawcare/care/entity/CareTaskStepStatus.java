package com.pawcare.care.entity;

public enum CareTaskStepStatus {
    PENDING("Chưa thực hiện"),
    COMPLETED("Đã hoàn thành"),
    SKIPPED("Bỏ qua");

    private final String displayName;

    CareTaskStepStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
