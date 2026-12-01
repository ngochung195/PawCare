package com.pawcare.health.entity;

public enum HealthRecordType {
    VET_VISIT("Khám bệnh"),
    ALLERGY("Dị ứng"),
    CHRONIC_CONDITION("Bệnh nền"),
    CARE_NOTE("Ghi chú sức khỏe");

    private final String displayName;

    HealthRecordType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
