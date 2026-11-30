package com.pawcare.pet.entity;

public enum PetStatus {
    ACTIVE("Đang hoạt động"),
    ARCHIVED("Đã lưu trữ");

    private final String displayName;

    PetStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
