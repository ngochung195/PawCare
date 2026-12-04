package com.pawcare.pet.entity;

public enum PetAccessScope {
    FULL("Toàn quyền hồ sơ"),
    SERVICE_BASIC("Thông tin dịch vụ cơ bản");

    private final String displayName;

    PetAccessScope(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
