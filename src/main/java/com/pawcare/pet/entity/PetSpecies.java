package com.pawcare.pet.entity;

public enum PetSpecies {
    DOG("Chó"),
    CAT("Mèo"),
    BIRD("Chim"),
    RABBIT("Thỏ"),
    HAMSTER("Chuột Hamster"),
    OTHER("Khác");

    private final String displayName;

    PetSpecies(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
