package com.pawcare.appointment.entity;

public enum AppointmentStaffStatus {
    ACTIVE("Đang phụ trách"),
    UNASSIGNED("Đã thay đổi / Gỡ");

    private final String displayName;

    AppointmentStaffStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
