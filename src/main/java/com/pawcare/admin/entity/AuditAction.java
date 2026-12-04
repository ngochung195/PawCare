package com.pawcare.admin.entity;

public enum AuditAction {
    USER_LOCK("Khóa tài khoản"),
    USER_UNLOCK("Mở khóa tài khoản"),
    USER_ROLE_CHANGE("Thay đổi vai trò"),
    JOIN_REQUEST_APPROVE("Duyệt yêu cầu tham gia tổ chức"),
    JOIN_REQUEST_REJECT("Từ chối yêu cầu tham gia tổ chức"),
    OWNERSHIP_TRANSFER_REQUESTED("Khởi tạo chuyển quyền sở hữu tổ chức"),
    OWNERSHIP_TRANSFER_COMPLETED("Hoàn tất chuyển quyền sở hữu tổ chức"),
    OWNERSHIP_TRANSFER_REJECTED("Từ chối tiếp nhận quyền sở hữu tổ chức"),
    OWNERSHIP_TRANSFER_CANCELLED("Hủy yêu cầu chuyển quyền sở hữu tổ chức"),
    ADMIN_OTHER("Thao tác quản trị khác");

    private final String displayName;

    AuditAction(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
