package com.pawcare.appointment.entity;

public enum StaffAssignmentRole {
    PRIMARY("Phụ trách chính"),
    ASSISTANT("Hỗ trợ");

    private final String displayName;

    StaffAssignmentRole(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
