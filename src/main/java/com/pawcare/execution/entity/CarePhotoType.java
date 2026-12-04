package com.pawcare.execution.entity;

public enum CarePhotoType {
    BEFORE("Trước khi làm"),
    AFTER("Sau khi làm"),
    OTHER("Khác");

    private final String displayName;

    CarePhotoType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
