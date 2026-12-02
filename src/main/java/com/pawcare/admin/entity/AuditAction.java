package com.pawcare.admin.entity;

public enum AuditAction {
    USER_LOCK("Khóa tài khoản"),
    USER_UNLOCK("Mở khóa tài khoản"),
    USER_ROLE_CHANGE("Thay đổi vai trò"),
    ADMIN_OTHER("Thao tác quản trị khác");

    private final String displayName;

    AuditAction(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
