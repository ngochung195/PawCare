package com.pawcare.pet.entity;

public enum OrganizationPetLinkStatus {
    ACTIVE("Đang liên kết"),
    INACTIVE("Đã ngừng liên kết");

    private final String displayName;

    OrganizationPetLinkStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
