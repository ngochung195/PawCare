package com.pawcare.execution.entity;

public enum CareStepStatus {
    PENDING("Chờ thực hiện"),
    IN_PROGRESS("Đang thực hiện"),
    COMPLETED("Đã hoàn thành"),
    SKIPPED("Đã bỏ qua");

    private final String displayName;

    CareStepStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean isResolved() {
        return this == COMPLETED || this == SKIPPED;
    }
}
