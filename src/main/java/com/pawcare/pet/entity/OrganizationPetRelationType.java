package com.pawcare.pet.entity;

public enum OrganizationPetRelationType {
    MANAGED_BY_HOUSEHOLD("Hộ gia đình quản lý"),
    SERVICED_BY_SHOP("Cửa hàng đang phục vụ"),
    OWNED_BY_RETAIL("Thuộc quyền sở hữu cửa hàng");

    private final String displayName;

    OrganizationPetRelationType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
