package com.pawcare.organization.entity;

public enum OrganizationType {
    HOUSEHOLD("Hộ gia đình", "HH", true),
    PET_SHOP("Cửa hàng chăm sóc thú cưng", "PS", true),
    PET_RETAIL("Cửa hàng kinh doanh thú cưng", "PR", false),
    VETERINARY("Phòng khám thú y", "VT", false),
    PET_BOARDING("Cơ sở lưu trú thú cưng", "PB", false);

    private final String displayName;
    private final String codePrefix;
    private final boolean enabledInCurrentPhase;

    OrganizationType(String displayName, String codePrefix, boolean enabledInCurrentPhase) {
        this.displayName = displayName;
        this.codePrefix = codePrefix;
        this.enabledInCurrentPhase = enabledInCurrentPhase;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getCodePrefix() {
        return codePrefix;
    }

    public boolean isEnabledInCurrentPhase() {
        return enabledInCurrentPhase;
    }
}
