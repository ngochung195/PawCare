package com.pawcare.security;

import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.household.repository.HouseholdMemberRepository;
import org.springframework.stereotype.Component;

/**
 * Resource-level authorization guard for Household data isolation.
 * System ADMIN role does NOT bypass this guard.
 */
@Component
public class HouseholdAccessGuard {

    private final HouseholdMemberRepository memberRepository;

    public HouseholdAccessGuard(HouseholdMemberRepository memberRepository) {
        this.memberRepository = memberRepository;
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
        if (member.getRole() != HouseholdRole.OWNER) {
            throw new AccessDeniedHouseholdException("Chỉ Chủ hộ mới có quyền thực hiện thao tác này.");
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
        if (member.getRole() != HouseholdRole.OWNER) {
            throw new AccessDeniedHouseholdException("Chỉ Chủ hộ mới có quyền thực hiện thao tác này.");
        }
        return member;
    }
}
