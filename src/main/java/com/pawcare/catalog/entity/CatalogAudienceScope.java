package com.pawcare.catalog.entity;

public enum CatalogAudienceScope {
    PET_SHOP("Cửa hàng thú cưng"),
    HOUSEHOLD("Hộ gia đình"),
    BOTH("Dùng chung");

    private final String displayName;

    CatalogAudienceScope(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
