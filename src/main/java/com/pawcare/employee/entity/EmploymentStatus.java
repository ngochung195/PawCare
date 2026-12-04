package com.pawcare.employee.entity;

public enum EmploymentStatus {
    ACTIVE("Đang làm việc"),
    ON_LEAVE("Tạm nghỉ phép"),
    RESIGNED("Đã nghỉ việc");

    private final String displayName;

    EmploymentStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
