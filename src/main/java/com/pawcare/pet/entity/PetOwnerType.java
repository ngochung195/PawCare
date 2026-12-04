package com.pawcare.pet.entity;

public enum PetOwnerType {
    HOUSEHOLD("Hộ gia đình"),
    CUSTOMER("Khách hàng"),
    ORGANIZATION("Tổ chức / Cửa hàng");

    private final String displayName;

    PetOwnerType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
