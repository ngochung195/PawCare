package com.pawcare.appointment.entity;

public enum AppointmentTaskStatus {
    PENDING("Chờ thực hiện"),
    IN_PROGRESS("Đang thực hiện"),
    COMPLETED("Đã hoàn thành"),
    SKIPPED("Bỏ qua"),
    CANCELLED("Đã hủy");

    private final String displayName;

    AppointmentTaskStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
