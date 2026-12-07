package com.pawcare.admin.entity;

public enum AuditAction {
    // Existing System Admin & Org Governance actions (preserved)
    USER_LOCK("Khóa tài khoản"),
    USER_UNLOCK("Mở khóa tài khoản"),
    USER_ROLE_CHANGE("Thay đổi vai trò hệ thống"),
    JOIN_REQUEST_APPROVE("Duyệt yêu cầu tham gia tổ chức"),
    JOIN_REQUEST_REJECT("Từ chối yêu cầu tham gia tổ chức"),
    OWNERSHIP_TRANSFER_REQUESTED("Khởi tạo chuyển quyền sở hữu tổ chức"),
    OWNERSHIP_TRANSFER_COMPLETED("Hoàn tất chuyển quyền sở hữu tổ chức"),
    OWNERSHIP_TRANSFER_REJECTED("Từ chối tiếp nhận quyền sở hữu tổ chức"),
    OWNERSHIP_TRANSFER_CANCELLED("Hủy yêu cầu chuyển quyền sở hữu tổ chức"),
    ADMIN_OTHER("Thao tác quản trị khác"),

    // Prompt 23: Multi-Organization Audit Actions
    ORGANIZATION_CREATED("Tạo tổ chức"),
    ORGANIZATION_UPDATED("Cập nhật thông tin tổ chức"),
    ORGANIZATION_LOCKED("Khóa / Mở khóa tổ chức"),
    MEMBER_ADDED("Thêm thành viên tổ chức"),
    MEMBER_REMOVED("Gỡ thành viên khỏi tổ chức"),
    ROLE_CHANGED("Thay đổi vai trò trong tổ chức"),
    PERMISSION_CHANGED("Thay đổi quyền hạn vai trò"),
    CUSTOMER_CREATED("Tạo khách hàng"),
    CUSTOMER_UPDATED("Cập nhật khách hàng"),
    PET_OWNERSHIP_CHANGED("Thay đổi quyền sở hữu / liên kết thú cưng"),
    EMPLOYEE_CHANGED("Thay đổi hồ sơ nhân viên"),
    SHIFT_ASSIGNMENT_CHANGED("Thay đổi phân công ca làm việc"),
    APPOINTMENT_CREATED("Tạo lịch hẹn"),
    APPOINTMENT_UPDATED("Cập nhật lịch hẹn"),
    APPOINTMENT_CANCELLED("Hủy lịch hẹn"),
    APPOINTMENT_STAFF_CHANGED("Thay đổi nhân viên phụ trách lịch hẹn"),
    CARE_STEP_UPDATED("Cập nhật bước chăm sóc"),
    CARE_PHOTO_UPLOADED("Tải lên ảnh minh chứng chăm sóc"),
    APPOINTMENT_COMPLETED("Hoàn thành lịch hẹn");

    private final String displayName;

    AuditAction(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
