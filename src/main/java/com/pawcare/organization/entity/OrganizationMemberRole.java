package com.pawcare.organization.entity;

/**
 * Transitional role column on organization_members prior to Dynamic RBAC (Prompt 7).
 * Will be backfilled into organization_member_roles when Dynamic RBAC is introduced.
 */
public enum OrganizationMemberRole {
    OWNER("Chủ sở hữu"),
    MANAGER("Quản lý"),
    STAFF("Nhân viên"),
    MEMBER("Thành viên");

    private final String displayName;

    OrganizationMemberRole(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
