package com.pawcare.care.entity;

public enum CareTaskType {
    FEEDING("Cho ăn"),
    WALKING("Đi dạo"),
    BATHING("Tắm rửa"),
    CLEANING("Vệ sinh"),
    MEDICATION_REMINDER("Nhắc uống thuốc (theo chỉ định)"),
    GROOMING("Chăm sóc lông / móng"),
    VET_APPOINTMENT("Lịch hẹn thú y"),
    OTHER("Khác");

    private final String displayName;

    CareTaskType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
