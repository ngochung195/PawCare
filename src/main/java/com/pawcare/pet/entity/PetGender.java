package com.pawcare.pet.entity;

public enum PetGender {
    MALE("Đực"),
    FEMALE("Cái"),
    UNKNOWN("Chưa rõ");

    private final String displayName;

    PetGender(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
