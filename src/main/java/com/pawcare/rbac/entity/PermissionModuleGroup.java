package com.pawcare.rbac.entity;

public enum PermissionModuleGroup {
    ORGANIZATION("Tổ chức"),
    MEMBER("Thành viên"),
    ROLE("Vai trò & Quyền"),
    CUSTOMER("Khách hàng"),
    PET("Thú cưng"),
    EMPLOYEE("Nhân viên"),
    SHIFT("Ca làm việc"),
    CATALOG("Danh mục dịch vụ"),
    APPOINTMENT("Lịch hẹn"),
    EXECUTION("Thực hiện chăm sóc"),
    JOURNAL("Nhật ký chăm sóc"),
    AUDIT("Nhật ký kiểm toán");

    private final String displayName;

    PermissionModuleGroup(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
