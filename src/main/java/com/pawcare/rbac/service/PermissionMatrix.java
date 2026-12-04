package com.pawcare.rbac.service;

import com.pawcare.organization.entity.OrganizationMemberRole;
import com.pawcare.organization.entity.OrganizationType;

import java.util.Map;
import java.util.Set;

/**
 * Canonical Permission codes and default Permission Matrix per Organization role.
 * Matches V12__create_dynamic_rbac_tables_and_seed.sql exactly and NEVER grants SYSTEM permissions.
 */
public final class PermissionMatrix {

    private PermissionMatrix() {
    }

    // ORGANIZATION
    public static final String ORG_VIEW = "ORG_VIEW";
    public static final String ORG_MANAGE = "ORG_MANAGE";

    // MEMBER
    public static final String MEMBER_VIEW = "MEMBER_VIEW";
    public static final String MEMBER_MANAGE = "MEMBER_MANAGE";

    // ROLE
    public static final String ROLE_VIEW = "ROLE_VIEW";
    public static final String ROLE_MANAGE = "ROLE_MANAGE";
    public static final String SYSTEM_ROLE_MANAGE = "SYSTEM_ROLE_MANAGE";

    // CUSTOMER
    public static final String CUSTOMER_VIEW = "CUSTOMER_VIEW";
    public static final String CUSTOMER_MANAGE = "CUSTOMER_MANAGE";

    // PET
    public static final String PET_VIEW = "PET_VIEW";
    public static final String PET_MANAGE = "PET_MANAGE";

    // EMPLOYEE
    public static final String EMPLOYEE_VIEW = "EMPLOYEE_VIEW";
    public static final String EMPLOYEE_MANAGE = "EMPLOYEE_MANAGE";

    // SHIFT
    public static final String SHIFT_VIEW = "SHIFT_VIEW";
    public static final String SHIFT_MANAGE = "SHIFT_MANAGE";

    // CATALOG
    public static final String CATALOG_VIEW = "CATALOG_VIEW";
    public static final String CATALOG_MANAGE = "CATALOG_MANAGE";

    // APPOINTMENT
    public static final String APPOINTMENT_VIEW_OWN = "APPOINTMENT_VIEW_OWN";
    public static final String APPOINTMENT_VIEW_ALL = "APPOINTMENT_VIEW_ALL";
    public static final String APPOINTMENT_MANAGE = "APPOINTMENT_MANAGE";

    // EXECUTION
    public static final String EXECUTION_PERFORM = "EXECUTION_PERFORM";

    // JOURNAL
    public static final String JOURNAL_VIEW = "JOURNAL_VIEW";
    public static final String JOURNAL_WRITE = "JOURNAL_WRITE";

    // AUDIT
    public static final String AUDIT_VIEW = "AUDIT_VIEW";

    public static final String ROLE_HH_OWNER = "HH_OWNER";
    public static final String ROLE_HH_MEMBER = "HH_MEMBER";
    public static final String ROLE_SHOP_OWNER = "SHOP_OWNER";
    public static final String ROLE_SHOP_MANAGER = "SHOP_MANAGER";
    public static final String ROLE_SHOP_RECEPTIONIST = "SHOP_RECEPTIONIST";
    public static final String ROLE_SHOP_STAFF = "SHOP_STAFF";

    public static final Set<String> SYSTEM_ONLY_PERMISSIONS = Set.of(
            SYSTEM_ROLE_MANAGE,
            "SYSTEM_ADMIN"
    );

    public static final Set<String> HH_OWNER_PERMISSIONS = Set.of(
            ORG_VIEW, ORG_MANAGE,
            MEMBER_VIEW, MEMBER_MANAGE,
            PET_VIEW, PET_MANAGE,
            CATALOG_VIEW,
            JOURNAL_VIEW, JOURNAL_WRITE,
            AUDIT_VIEW
    );

    public static final Set<String> HH_MEMBER_PERMISSIONS = Set.of(
            ORG_VIEW,
            MEMBER_VIEW,
            PET_VIEW, PET_MANAGE,
            CATALOG_VIEW,
            JOURNAL_VIEW, JOURNAL_WRITE
    );

    public static final Set<String> SHOP_OWNER_PERMISSIONS = Set.of(
            ORG_VIEW, ORG_MANAGE,
            MEMBER_VIEW, MEMBER_MANAGE,
            ROLE_VIEW, ROLE_MANAGE,
            CUSTOMER_VIEW, CUSTOMER_MANAGE,
            PET_VIEW, PET_MANAGE,
            EMPLOYEE_VIEW, EMPLOYEE_MANAGE,
            SHIFT_VIEW, SHIFT_MANAGE,
            CATALOG_VIEW, CATALOG_MANAGE,
            APPOINTMENT_VIEW_OWN, APPOINTMENT_VIEW_ALL, APPOINTMENT_MANAGE,
            EXECUTION_PERFORM,
            JOURNAL_VIEW, JOURNAL_WRITE,
            AUDIT_VIEW
    );

    public static final Set<String> SHOP_MANAGER_PERMISSIONS = Set.of(
            ORG_VIEW,
            MEMBER_VIEW, MEMBER_MANAGE,
            ROLE_VIEW,
            CUSTOMER_VIEW, CUSTOMER_MANAGE,
            PET_VIEW, PET_MANAGE,
            EMPLOYEE_VIEW, EMPLOYEE_MANAGE,
            SHIFT_VIEW, SHIFT_MANAGE,
            CATALOG_VIEW, CATALOG_MANAGE,
            APPOINTMENT_VIEW_OWN, APPOINTMENT_VIEW_ALL, APPOINTMENT_MANAGE,
            EXECUTION_PERFORM,
            JOURNAL_VIEW, JOURNAL_WRITE,
            AUDIT_VIEW
    );

    public static final Set<String> SHOP_RECEPTIONIST_PERMISSIONS = Set.of(
            ORG_VIEW,
            CUSTOMER_VIEW, CUSTOMER_MANAGE,
            PET_VIEW, PET_MANAGE,
            SHIFT_VIEW,
            CATALOG_VIEW,
            APPOINTMENT_VIEW_ALL, APPOINTMENT_MANAGE,
            JOURNAL_VIEW
    );

    public static final Set<String> SHOP_STAFF_PERMISSIONS = Set.of(
            ORG_VIEW,
            CUSTOMER_VIEW, CUSTOMER_MANAGE,
            PET_VIEW, PET_MANAGE,
            SHIFT_VIEW,
            CATALOG_VIEW,
            APPOINTMENT_VIEW_OWN,
            EXECUTION_PERFORM,
            JOURNAL_VIEW, JOURNAL_WRITE
    );

    private static final Map<String, Set<String>> DEFAULT_ROLE_MATRIX = Map.of(
            ROLE_HH_OWNER, HH_OWNER_PERMISSIONS,
            ROLE_HH_MEMBER, HH_MEMBER_PERMISSIONS,
            ROLE_SHOP_OWNER, SHOP_OWNER_PERMISSIONS,
            ROLE_SHOP_MANAGER, SHOP_MANAGER_PERMISSIONS,
            ROLE_SHOP_RECEPTIONIST, SHOP_RECEPTIONIST_PERMISSIONS,
            ROLE_SHOP_STAFF, SHOP_STAFF_PERMISSIONS
    );

    public static String defaultRoleCodeFor(OrganizationType orgType, OrganizationMemberRole memberRole) {
        if (orgType == OrganizationType.HOUSEHOLD) {
            return (memberRole == OrganizationMemberRole.OWNER) ? ROLE_HH_OWNER : ROLE_HH_MEMBER;
        }
        if (memberRole == OrganizationMemberRole.OWNER) {
            return ROLE_SHOP_OWNER;
        }
        if (memberRole == OrganizationMemberRole.MANAGER) {
            return ROLE_SHOP_MANAGER;
        }
        return ROLE_SHOP_STAFF;
    }

    public static Set<String> defaultPermissionsForRoleCode(String roleCode) {
        if (roleCode == null) {
            return Set.of();
        }
        return DEFAULT_ROLE_MATRIX.getOrDefault(roleCode.trim().toUpperCase(), Set.of());
    }

    public static boolean isSystemOnlyPermission(String permissionCode) {
        if (permissionCode == null) {
            return false;
        }
        String normalized = permissionCode.trim().toUpperCase();
        return SYSTEM_ONLY_PERMISSIONS.contains(normalized) || normalized.startsWith("SYSTEM_");
    }

    public static boolean isOwnerLevelRoleCode(String roleCode) {
        if (roleCode == null) {
            return false;
        }
        String normalized = roleCode.trim().toUpperCase();
        return ROLE_HH_OWNER.equals(normalized) || ROLE_SHOP_OWNER.equals(normalized);
    }

    public static boolean isOwnerLevelPermission(String permissionCode) {
        if (permissionCode == null) {
            return false;
        }
        return ORG_MANAGE.equals(permissionCode.trim().toUpperCase());
    }

    public static String ownerRoleCodeFor(OrganizationType orgType) {
        return (orgType == OrganizationType.HOUSEHOLD) ? ROLE_HH_OWNER : ROLE_SHOP_OWNER;
    }

    public static String demotedOwnerRoleCodeFor(OrganizationType orgType) {
        return (orgType == OrganizationType.HOUSEHOLD) ? ROLE_HH_MEMBER : ROLE_SHOP_MANAGER;
    }
}
