package com.pawcare.rbac.entity;

public enum RoleScope {
    SYSTEM("Toàn hệ thống"),
    ORGANIZATION("Theo tổ chức");

    private final String displayName;

    RoleScope(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
