package com.pawcare.care.entity;

public enum CareTaskPhotoType {
    BEFORE("Ảnh trước khi thực hiện"),
    AFTER("Ảnh sau khi thực hiện"),
    OTHER("Ảnh bổ sung");

    private final String displayName;

    CareTaskPhotoType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
