package com.pawcare.admin.entity;

public enum AuditResult {
    SUCCESS("Thành công"),
    FAILURE("Thất bại");

    private final String displayName;

    AuditResult(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
