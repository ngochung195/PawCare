package com.pawcare.shift.entity;

public enum ShiftAssignmentStatus {
    SCHEDULED("Đã phân công"),
    WORKING("Đang làm ca"),
    COMPLETED("Đã hoàn thành"),
    OFF("Đã hủy / Nghỉ ca"),
    ABSENT("Vắng mặt");

    private final String displayName;

    ShiftAssignmentStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean occupiesEmployeeSchedule() {
        return this == SCHEDULED || this == WORKING || this == COMPLETED;
    }

    public boolean allowsAppointmentAssignment() {
        return this == SCHEDULED || this == WORKING;
    }
}
