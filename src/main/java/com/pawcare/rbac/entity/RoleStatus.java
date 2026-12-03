package com.pawcare.rbac.entity;

public enum RoleStatus {
    ACTIVE("Đang hoạt động"),
    INACTIVE("Tạm ngưng");

    private final String displayName;

    RoleStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
