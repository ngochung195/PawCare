package com.pawcare.security;

import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.household.repository.HouseholdMemberRepository;
import com.pawcare.rbac.service.PermissionCheckService;
import com.pawcare.rbac.service.PermissionMatrix;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Resource-level authorization guard for Household data isolation.
 * Integrates with Dynamic RBAC PermissionCheckService while retaining compatibility
 * with legacy HouseholdRole checks. System ADMIN role does NOT bypass this guard.
 */
@Component
public class HouseholdAccessGuard {

    private final HouseholdMemberRepository memberRepository;
    private final PermissionCheckService permissionCheckService;

    @Autowired
    public HouseholdAccessGuard(
            HouseholdMemberRepository memberRepository,
            PermissionCheckService permissionCheckService
    ) {
        this.memberRepository = memberRepository;
        this.permissionCheckService = permissionCheckService;
    }

    public HouseholdAccessGuard(HouseholdMemberRepository memberRepository) {
        this(memberRepository, null);
    }

    public HouseholdMember requireActiveMember(Long userId, Long householdId) {
        HouseholdMember member = requireMemberAllowLocked(userId, householdId);
        if (member.getHousehold().getStatus() != HouseholdStatus.ACTIVE) {
            throw new AccessDeniedHouseholdException("Hộ gia đình này hiện đang bị khóa. Hãy mở khóa trước khi thao tác.");
        }
        return member;
    }

    public HouseholdMember requireOwner(Long userId, Long householdId) {
        HouseholdMember member = requireActiveMember(userId, householdId);
        if (!hasHouseholdPermission(userId, member, PermissionMatrix.ORG_MANAGE, false)) {
            throw new AccessDeniedHouseholdException("Chỉ Chủ hộ mới có quyền thực hiện thao tác này.");
        }
        return member;
    }

    public HouseholdMember requirePermission(Long userId, Long householdId, String permissionCode) {
        HouseholdMember member = requireActiveMember(userId, householdId);
        if (!hasHouseholdPermission(userId, member, permissionCode, false)) {
            throw new AccessDeniedHouseholdException("Bạn không có quyền thực hiện thao tác này (" + permissionCode + ").");
        }
        return member;
    }

    public HouseholdMember requireMemberAllowLocked(Long userId, Long householdId) {
        if (userId == null || householdId == null) {
            throw new AccessDeniedHouseholdException("Bạn không có quyền truy cập hộ gia đình này.");
        }
        HouseholdMember member = memberRepository
                .findActiveMembership(householdId, userId, MemberStatus.ACTIVE)
                .orElseThrow(() -> new AccessDeniedHouseholdException("Bạn không phải thành viên của hộ gia đình này."));

        if (member.getHousehold().getStatus() == HouseholdStatus.DELETED) {
            throw new AccessDeniedHouseholdException("Hộ gia đình này đã bị xóa và không còn tồn tại.");
        }
        return member;
    }

    public HouseholdMember requireOwnerAllowLocked(Long userId, Long householdId) {
        HouseholdMember member = requireMemberAllowLocked(userId, householdId);
        if (!hasHouseholdPermission(userId, member, PermissionMatrix.ORG_MANAGE, true)) {
            throw new AccessDeniedHouseholdException("Chỉ Chủ hộ mới có quyền thực hiện thao tác này.");
        }
        return member;
    }

    public boolean hasPermissionAllowLocked(Long userId, Long householdId, String permissionCode) {
        if (userId == null || householdId == null) {
            return false;
        }
        return memberRepository.findActiveMembership(householdId, userId, MemberStatus.ACTIVE)
                .filter(m -> m.getHousehold().getStatus() != HouseholdStatus.DELETED)
                .map(m -> hasHouseholdPermission(userId, m, permissionCode, true))
                .orElse(false);
    }

    private boolean hasHouseholdPermission(
            Long userId,
            HouseholdMember member,
            String permissionCode,
            boolean allowLocked
    ) {
        if (permissionCheckService != null
                && member.getHousehold() != null
                && member.getHousehold().getOrganization() != null
                && member.getHousehold().getOrganization().getId() != null) {
            Long orgId = member.getHousehold().getOrganization().getId();
            var dynamicResult = permissionCheckService.evaluatePermissionIfMemberExists(
                    userId, orgId, permissionCode, allowLocked
            );
            if (dynamicResult.isPresent()) {
                return dynamicResult.get();
            }
        }
        // Fallback for legacy unit/repository tests without organization_members row synced
        String fallbackRoleCode = (member.getRole() == HouseholdRole.OWNER)
                ? PermissionMatrix.ROLE_HH_OWNER
                : PermissionMatrix.ROLE_HH_MEMBER;
        return PermissionMatrix.defaultPermissionsForRoleCode(fallbackRoleCode)
                .contains(permissionCode == null ? "" : permissionCode.trim().toUpperCase());
    }
}
